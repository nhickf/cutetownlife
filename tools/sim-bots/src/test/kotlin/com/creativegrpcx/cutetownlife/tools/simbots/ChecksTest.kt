package com.creativegrpcx.cutetownlife.tools.simbots

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Every check on hand-made CSVs: one that passes it and one that warns. */
class ChecksTest {
    private val book = CheckBooks.load()

    private fun rows(text: String) = CsvTable.parse(text.trimIndent()).records()

    /** The rule's own verdict, a report-only check's included ([aReportOnlyCheckIsMeasuredWithoutAVerdict]). */
    private fun verdict(id: String, vararg seeds: SeedTables): Verdict {
        val spec = book.checks.single { it.id == id }.copy(reportOnly = false)
        return runChecks(seeds.toList(), CheckBook(listOf(spec))).single().verdict
    }

    /** The rule's measured text, as the checks table prints it. */
    private fun measured(id: String, vararg seeds: SeedTables): String {
        val spec = book.checks.single { it.id == id }
        return runChecks(seeds.toList(), CheckBook(listOf(spec))).single().measured
    }

    private fun assertPassAndWarn(id: String, pass: SeedTables, warn: SeedTables) {
        assertEquals(Verdict.PASS, verdict(id, pass), "$id: the passing table")
        assertEquals(Verdict.WARN, verdict(id, warn), "$id: the warning table")
    }

    /** One day's rows for actors given as `actor,kind,role,style,gained_net_worth`-style lines. */
    private fun daily(header: String, vararg lines: String) = rows(header + "\n" + lines.joinToString("\n"))

    @Test
    fun priceStability() = assertPassAndWarn(
        "price_stability",
        SeedTables(112, goods = rows("good,avg_price_to_base\nrice,0.9\ncorn,1.3\ntomato,")),
        SeedTables(112, goods = rows("good,avg_price_to_base\nrice,0.9\ncorn,1.5")),
    )

    @Test
    fun moneySupply() {
        val header = "year,season,money_supply"
        fun town(vararg supply: Int) = rows(
            header + "\n" +
                supply.mapIndexed { i, s -> "${i / 4 + 1},${listOf("DRY", "RAINY", "TYPHOON", "COOL")[i % 4]},$s" }
                    .joinToString("\n"),
        )
        assertPassAndWarn(
            "money_supply",
            // Year 1 may jump (everyone starts poor); year 2 +20% a season, year 3 +10%.
            SeedTables(336, town = town(1_000, 5_000, 9_000, 10_000, 12_000, 14_000, 16_000, 18_000, 19_800, 21_000)),
            SeedTables(336, town = town(1_000, 5_000, 9_000, 10_000, 12_000, 14_000, 16_000, 18_000, 21_000, 23_000)),
        )
        assertEquals(Verdict.NA, verdict("money_supply", SeedTables(112, town = town(1_000, 2_000, 3_000, 4_000))))
    }

    @Test
    fun noRunaway() {
        val header = "day,actor,kind,gained_net_worth"
        assertPassAndWarn(
            "no_runaway",
            SeedTables(30, daily = daily(header, "30,p1,HUMAN,3000", "30,p2,HUMAN,1500", "30,p3,NEIGHBOR,1000")),
            SeedTables(30, daily = daily(header, "30,p1,HUMAN,3000", "30,p2,HUMAN,1500", "30,p3,NEIGHBOR,900")),
        )
        // Someone who gained nothing makes the ratio endless.
        assertEquals(
            Verdict.WARN,
            verdict("no_runaway", SeedTables(30, daily = daily(header, "30,p1,HUMAN,3000", "30,p2,HUMAN,0"))),
        )
    }

    @Test
    fun noLosingRole() {
        val header = "actor,role,style,income"
        assertPassAndWarn(
            "no_losing_role",
            SeedTables(112, actors = rows("$header\np1,FARMER,CAREFUL,500\np2,BUTCHER,CASUAL,-900")),
            SeedTables(112, actors = rows("$header\np1,FARMER,CAREFUL,500\np2,BUTCHER,CAREFUL,-900")),
        )
    }

    @Test
    fun aPurchaseIsNotLostIncome() {
        // The income checks leave wants out (CTL-407): a ₱25,000 house in a ₱13,000 season isn't a losing season.
        val header = "actor,role,style,income,flow_upgrades"
        val house = SeedTables(112, actors = rows("$header\np1,BUTCHER,CAREFUL,-12000,-25000"))
        assertEquals(Verdict.PASS, verdict("no_losing_role", house))
        val losing = SeedTables(112, actors = rows("$header\np1,BUTCHER,CAREFUL,-27000,-25000"))
        assertEquals(Verdict.WARN, verdict("no_losing_role", losing))
    }

    @Test
    fun noExploit() {
        val header = "actor,income,active_hours"
        assertPassAndWarn(
            "no_exploit",
            SeedTables(112, actors = rows("$header\np1,1000,10\np2,1500,10\np3,1900,10")),
            SeedTables(112, actors = rows("$header\np1,1000,10\np2,1500,10\np3,3100,10")),
        )
    }

    @Test
    fun noDebtSpiral() {
        val header = "actor,role,style,difficulty,debt"
        assertPassAndWarn(
            "no_debt_spiral",
            SeedTables(336, actors = rows("$header\np1,VENDOR,IDLE,,100\np1,VENDOR,IDLE,,0\np1,VENDOR,IDLE,,200")),
            SeedTables(336, actors = rows("$header\np1,VENDOR,IDLE,,0\np1,VENDOR,IDLE,,100\np1,VENDOR,IDLE,,200")),
        )
    }

    @Test
    fun sameSeat() {
        val header = "actor,role,style,difficulty,gained_net_worth"
        assertPassAndWarn(
            "same_seat",
            SeedTables(
                112,
                actors = rows("$header\np1,VENDOR,CAREFUL,,1000\np2,VENDOR,CAREFUL,,950\np3,VENDOR,CAREFUL,NORMAL,500"),
            ),
            SeedTables(112, actors = rows("$header\np1,VENDOR,CAREFUL,,1000\np2,VENDOR,CAREFUL,,850")),
        )
        val alone = SeedTables(112, actors = rows("$header\np1,VENDOR,CAREFUL,,1"))
        assertEquals(Verdict.NA, verdict("same_seat", alone))
    }

    @Test
    fun miningSafe() {
        val header = "actor,role,style,miner,mining_trips,mining_injuries"
        assertPassAndWarn(
            "mining_safe",
            // The greedy miner's injuries and a non-miner don't count.
            SeedTables(224, actors = rows("$header\np1,WORKER,CAREFUL,1,200,1\np2,WORKER,GREEDY,1,200,9")),
            SeedTables(224, actors = rows("$header\np1,WORKER,CAREFUL,1,200,3")),
        )
        val none = SeedTables(224, actors = rows("$header\np1,WORKER,CAREFUL,0,0,0"))
        assertEquals(Verdict.NA, verdict("mining_safe", none))
    }

    @Test
    fun miningInjuryCost() {
        val header = "actor,role,style,miner,mining_injuries,mining_days_lost"
        assertPassAndWarn(
            "mining_injury_cost",
            SeedTables(224, actors = rows("$header\np2,WORKER,GREEDY,1,4,7\np1,WORKER,CAREFUL,1,1,9")),
            SeedTables(224, actors = rows("$header\np2,WORKER,GREEDY,1,4,9")),
        )
        // No injury, nothing to measure.
        val none = SeedTables(224, actors = rows("$header\np2,WORKER,GREEDY,1,0,0"))
        assertEquals(Verdict.NA, verdict("mining_injury_cost", none))
    }

    @Test
    fun miningPay() {
        val header = "actor,role,style,miner,year,season,income,active_hours,mining_income,mining_hours"
        // The median core role, without the miners' own rows and season 1: ₱100 an hour.
        val roles = "p2,FARMER,CAREFUL,0,1,DRY,99999,1,0,0\np2,FARMER,CAREFUL,0,1,RAINY,800,10,0,0\n" +
            "p3,VENDOR,CAREFUL,0,1,RAINY,1000,10,0,0\np4,FISHER,CAREFUL,0,1,RAINY,1200,10,0,0\n"
        fun seed(miningIncome: Int, workerMining: Int? = null) = SeedTables(
            224,
            actors = rows(
                "$header\n$roles" +
                    "p1,FARMER,CAREFUL,1,1,RAINY,5000,20,$miningIncome,10" +
                    (workerMining?.let { "\np5,WORKER,CAREFUL,1,1,RAINY,5000,20,$it,10" } ?: ""),
            ),
        )
        assertPassAndWarn("mining_pay", seed(miningIncome = 750), seed(miningIncome = 950))
        val only = CheckBook(listOf(book.checks.single { it.id == "mining_pay" }))
        assertEquals("75%, mining P75/h, roles P100/h", runChecks(listOf(seed(750)), only).single().measured)
        // CTL-839: a WORKER-core miner isn't judged (it mines only when a trip beats its shift): far above the band, it
        // leaves the verdict and the farmer-miner's reading alone and prints in the detail.
        val withWorker = runChecks(listOf(seed(750, workerMining = 1_450)), only).single()
        assertEquals(Verdict.PASS, withWorker.verdict)
        assertEquals(
            "75%, mining P75/h, roles P100/h; worker-miner 145% (mining P145/h, not judged)",
            withWorker.measured,
        )
        // A run whose only miners are workers: n/a, with their reading.
        val workersOnly = SeedTables(
            224,
            actors = rows("$header\n$roles" + "p5,WORKER,CAREFUL,1,1,RAINY,5000,20,1450,10"),
        )
        val alone = runChecks(listOf(workersOnly), only).single()
        assertEquals(Verdict.NA, alone.verdict)
        assertEquals("n/a; worker-miner 145% (mining P145/h, not judged)", alone.measured)
    }

    @Test
    fun rolesEvenPerDay() {
        // CTL-802: a two-role run. The fisher works half the hours of the farmer but earns the same a day: even.
        // Per active hour it would read 100% off.
        val header = "actor,role,style,year,season,income,active_hours"
        val run = SeedTables(
            224,
            actors = rows("$header\np1,FARMER,CAREFUL,1,RAINY,2800,10\np2,FISHER,CAREFUL,1,RAINY,2800,5"),
        )
        val result = runChecks(listOf(run), CheckBook(listOf(book.checks.single { it.id == "roles_even" }))).single()
        assertEquals(Verdict.PASS, result.verdict)
        assertEquals("0% off, farmer per day P100/d, fisher per day P100/d", result.measured)
    }

    @Test
    fun rolesEven() {
        val header = "actor,role,style,year,season,income,active_hours"
        // Season 1 (year 1, Dry) is left out, whatever it earned.
        assertPassAndWarn(
            "roles_even",
            SeedTables(
                224,
                actors = rows(
                    "$header\np1,FARMER,CAREFUL,1,DRY,99999,1\np1,FARMER,CAREFUL,1,RAINY,1000,10\n" +
                        "p2,VENDOR,CAREFUL,1,RAINY,1100,10\np3,WORKER,CAREFUL,1,RAINY,900,10",
                ),
            ),
            SeedTables(
                224,
                actors = rows(
                    "$header\np1,FARMER,CAREFUL,1,RAINY,1000,10\np2,VENDOR,CAREFUL,1,RAINY,1500,10\n" +
                        "p3,WORKER,CAREFUL,1,RAINY,900,10",
                ),
            ),
        )
    }

    @Test
    fun jobsVsBusiness() {
        // Design Review M2 (CTL-852): the worker's side-job pay a shift hour against the median business role's
        // operating income a working hour (first action to bed), in the Village's 25-45%. The worker's own net income
        // (after its upgrades) doesn't count.
        val header = "actor,role,style,year,season,income,active_hours,flow_salary,working_hours,shift_hours"
        fun seed(workerPay: Int) = SeedTables(
            224,
            actors = rows(
                "$header\np1,FARMER,CAREFUL,1,RAINY,1000,4,0,10,0\np2,VENDOR,CAREFUL,1,RAINY,1200,5,0,12,0\n" +
                    "p3,WORKER,CAREFUL,1,RAINY,-5000,12,$workerPay,12,10",
            ),
        )
        assertPassAndWarn("jobs_vs_business", seed(350), seed(500))
        assertEquals(Verdict.WARN, verdict("jobs_vs_business", seed(200)))
        // Season 1 isn't measured: with only Dry rows there is nothing to compare.
        val dry =
            SeedTables(
                224,
                actors = rows("$header\np1,FARMER,CAREFUL,1,DRY,1000,4,0,10,0\np3,WORKER,CAREFUL,1,DRY,0,10,350,10,10"),
            )
        assertEquals(Verdict.NA, verdict("jobs_vs_business", dry))
        // Only shift hours are side-job hours: a worker's 20 working hours, 10 of them shifts (the rest the quarry or
        // the walk there), read ₱35 a shift hour (over all 20 it would read 17.5%, a warning).
        val miner = SeedTables(
            224,
            actors = rows(
                "$header,mining_hours\np1,FARMER,CAREFUL,1,RAINY,1000,4,0,10,0,0\n" +
                    "p2,VENDOR,CAREFUL,1,RAINY,1200,5,0,12,0,0\np3,WORKER,CAREFUL,1,RAINY,-5000,20,350,20,10,10",
            ),
        )
        assertEquals(Verdict.PASS, verdict("jobs_vs_business", miner))
    }

    @Test
    fun jobsVsBusinessCountsWaitingAtTheStall() {
        // CTL-852: a vendor that works 2 h of actions and waits 3 h at its stall has a 5-hour working day. The new
        // reading counts the 3 h (₱1,000 over 5 h: ₱200/h, the worker's ₱70 a shift hour is 35%, a pass); the old one
        // doesn't (₱1,000 over 2 active hours: ₱500/h, the worker's ₱70 an active hour is 14%, printed as report only).
        val header = "actor,role,style,year,season,income,active_hours,flow_salary,working_hours,shift_hours"
        val seed = SeedTables(
            224,
            actors = rows(
                "$header\np2,VENDOR,CAREFUL,1,RAINY,1000,2,0,5,0\np3,WORKER,CAREFUL,1,RAINY,0,4,280,4.5,4",
            ),
        )
        assertEquals(Verdict.PASS, verdict("jobs_vs_business", seed))
        val text = measured("jobs_vs_business", seed)
        assertTrue(text.startsWith("35%, jobs P70/h, business P200/h"), text)
        assertTrue("old (active hours, report) 14%: jobs P70/h, business P500/h" in text, text)
        assertTrue("vendor 0.1 / 0.2 h" in text, text)
    }

    @Test
    fun jobsVsBusinessIsReportOnlyInTheServers() {
        // CTL-860: the band describes the starting village. In a scenario its reportOnlyIn names (a server) the reading
        // is report only; elsewhere the same tables pass or warn. The detail names the median business role.
        val header = "actor,role,style,year,season,income,active_hours,flow_salary,working_hours,shift_hours"
        fun seed(workerPay: Int, scenario: String) = SeedTables(
            224,
            actors = rows(
                "$header\np1,FARMER,CAREFUL,1,RAINY,1000,4,0,10,0\np2,VENDOR,CAREFUL,1,RAINY,1500,5,0,12,0\n" +
                    "p4,BUTCHER,CAREFUL,1,RAINY,1500,5,0,10,0\np3,WORKER,CAREFUL,1,RAINY,-5000,12,$workerPay,12,10",
            ),
            scenario = scenario,
        )
        for (server in listOf("server-4", "server-4-live", "server-8", "idle-server", "latejoin")) {
            assertEquals(Verdict.REPORT, verdict("jobs_vs_business", seed(600, server)), server)
            assertEquals(Verdict.REPORT, verdict("jobs_vs_business", seed(350, server)), server)
        }
        assertEquals(Verdict.PASS, verdict("jobs_vs_business", seed(350, "solo")))
        assertEquals(Verdict.WARN, verdict("jobs_vs_business", seed(600, "solo")))
        // A working hour: farmer ₱100, vendor ₱125, butcher ₱150; the median is the vendor's.
        val text = measured("jobs_vs_business", seed(600, "server-8"))
        assertTrue(text.startsWith("48% (report), jobs P60/h, business P125/h"), text)
        assertTrue("report only in server-8" in text, text)
        assertTrue("median business role vendor;" in text, text)
        val solo = measured("jobs_vs_business", seed(350, "solo"), seed(350, "solo"))
        assertTrue("(2 of 2 seeds)" in solo, solo)
        assertTrue("report only" !in solo, solo)
    }

    @Test
    fun earlyTargets() {
        val header = "day,actor,role,style,net_flow"
        fun seed(week1: Int, lastWeek: Int) = SeedTables(
            30,
            daily = daily(
                header,
                *(
                    (1..7).map { "$it,p1,WORKER,CAREFUL,$week1" } +
                        (24..30).map { "$it,p1,WORKER,CAREFUL,$lastWeek" }
                    ).toTypedArray(),
            ),
        )
        // CTL-844 (PO, 2026-12-06): the worker's week 1 is 700..1200, the band of the other day-1 earners (side jobs pay
        // from day 1, no setup). CTL-851 (PO, 2026-12-07): its days 24-30 move from 938..1206 (the wage band x1.34, not
        // a target) to the vendor's and fisher's 1200..1800; with the perk at 19 a worker's first day reads P892.
        assertPassAndWarn("early_targets", seed(892, 1_300), seed(892, 1_000))
        assertEquals(Verdict.PASS, verdict("early_targets", seed(700, 1_200)), "the bands' ends are inside")
        assertEquals(Verdict.PASS, verdict("early_targets", seed(1_200, 1_800)), "the bands' other ends are inside")
        assertEquals(Verdict.WARN, verdict("early_targets", seed(699, 1_300)), "below week 1's bottom")
        assertEquals(Verdict.WARN, verdict("early_targets", seed(1_201, 1_300)), "above week 1's top")
        assertEquals(
            Verdict.WARN,
            verdict("early_targets", seed(550, 1_300)),
            "the old band (469..670) no longer passes",
        )
        assertEquals(Verdict.WARN, verdict("early_targets", seed(892, 1_199)), "below days 24-30's bottom")
        assertEquals(Verdict.WARN, verdict("early_targets", seed(892, 1_801)), "above days 24-30's top")
    }

    @Test
    fun theFisherHasEarlyTargetsOfItsOwn() {
        val header = "day,actor,role,style,net_flow"
        fun seed(week1: Int, lastWeek: Int) = SeedTables(
            30,
            daily = daily(
                header,
                *(
                    (1..7).map { "$it,p1,FISHER,CAREFUL,$week1" } +
                        (24..30).map { "$it,p1,FISHER,CAREFUL,$lastWeek" }
                    ).toTypedArray(),
            ),
        )
        // CTL-834 (PO 2026-12-06): week 1 700..1200, days 24-30 1200..1800, ±20% of the median role a day (P1,515).
        assertPassAndWarn("early_targets", seed(1_078, 1_343), seed(400, 1_343))
        assertEquals(Verdict.PASS, verdict("early_targets", seed(700, 1_800)), "the bands' ends are inside")
        assertEquals(Verdict.WARN, verdict("early_targets", seed(1_078, 2_000)), "the farmer's band no longer applies")
        assertEquals(Verdict.WARN, verdict("early_targets", seed(1_201, 1_343)), "above week 1's top")
    }

    @Test
    fun theFarmerHasAWeek1BandOfItsOwnAndAClimb() {
        val header = "day,actor,role,style,net_flow"
        fun seed(week1: Int, lastWeek: Int) = SeedTables(
            30,
            daily = daily(
                header,
                *(
                    (1..7).map { "$it,p1,FARMER,CAREFUL,$week1" } +
                        (24..30).map { "$it,p1,FARMER,CAREFUL,$lastWeek" }
                    ).toTypedArray(),
            ),
        )
        // CTL-841 (PO 2026-12-06): week 1 600..900, days 24-30 1800..2500, and days 24-30 at least 2.5x week 1.
        // Simulation 47634161265's solo farmer (P750 -> P2,259, 3.0x) passes; P800 -> P1,900 is in both bands but
        // climbs only 2.4x.
        assertPassAndWarn("early_targets", seed(750, 2_259), seed(800, 1_900))
        assertTrue(
            "farmer climb 2.38× ✗" in measured("early_targets", seed(800, 1_900)),
            measured("early_targets", seed(800, 1_900)),
        )
        assertTrue("farmer climb 3.01×" in measured("early_targets", seed(750, 2_259)))
        assertEquals(Verdict.PASS, verdict("early_targets", seed(600, 1_800)), "3.0x, the bands' bottoms")
        assertEquals(Verdict.PASS, verdict("early_targets", seed(720, 1_800)), "exactly 2.5x is inside")
        assertEquals(Verdict.WARN, verdict("early_targets", seed(500, 1_800)), "the old band's top is below the new")
        assertEquals(Verdict.WARN, verdict("early_targets", seed(901, 2_500)), "above week 1's top")
    }

    @Test
    fun theVendorAndButcherAreReportOnlyInServers() {
        // CTL-849 (PO on #241): the bands describe the starting village; in server scenarios the vendor's and the
        // butcher's readings are report only, with demand per stall beside them. Simulation 47676496772's server-4
        // vendor (P1,719 / P1,835) is above both bands.
        val header = "day,actor,role,style,net_flow"
        fun seed(scenario: String, role: String, week1: Int, lastWeek: Int, size: String = "2.0") = SeedTables(
            30,
            daily = daily(
                header,
                *(
                    (1..14).map { "$it,p1,$role,CAREFUL,$week1" } +
                        (24..30).map { "$it,p1,$role,CAREFUL,$lastWeek" }
                    ).toTypedArray(),
            ),
            town = rows("year,season,size_factor\n1,DRY,$size"),
            scenario = scenario,
        )
        assertEquals(Verdict.REPORT, verdict("early_targets", seed("server-4", "VENDOR", 1_719, 1_835)))
        assertEquals(Verdict.WARN, verdict("early_targets", seed("solo", "VENDOR", 1_719, 1_835)), "solo still judged")
        assertEquals(Verdict.REPORT, verdict("early_targets", seed("server-8", "BUTCHER", 500, 3_130)))
        assertEquals(Verdict.WARN, verdict("early_targets", seed("solo", "BUTCHER", 500, 3_130)), "solo still judged")
        listOf("server-4", "server-4-live", "server-8", "idle-server", "latejoin").forEach {
            assertEquals(Verdict.REPORT, verdict("early_targets", seed(it, "VENDOR", 1_719, 1_835)), it)
        }
        val text = measured("early_targets", seed("server-4", "VENDOR", 1_719, 1_835))
        assertTrue("vendor week 1 P1,719 (report)" in text, text)
        assertTrue("report only in server-4 (CTL-849), demand per stall: vendor 2.00" in text, text)
        assertTrue("✗" !in text, text)
    }

    @Test
    fun aServersOtherRolesAreStillJudged() {
        // CTL-849: only the vendor and the butcher are report only; a farmer out of band in server-4 still warns, and
        // the vendor in band beside it doesn't change that.
        val header = "day,actor,role,style,net_flow"
        val seed = SeedTables(
            30,
            daily = daily(
                header,
                *(
                    (1..7).map { "$it,p1,FARMER,CAREFUL,300" } + (24..30).map { "$it,p1,FARMER,CAREFUL,2000" } +
                        (1..7).map { "$it,p2,VENDOR,CAREFUL,1719" } + (24..30).map { "$it,p2,VENDOR,CAREFUL,1835" }
                    ).toTypedArray(),
            ),
            scenario = "server-4",
        )
        assertEquals(Verdict.WARN, verdict("early_targets", seed))
        val passing = SeedTables(
            30,
            daily = daily(
                header,
                *(
                    (1..7).map { "$it,p1,FARMER,CAREFUL,750" } + (24..30).map { "$it,p1,FARMER,CAREFUL,2259" } +
                        (1..7).map { "$it,p2,VENDOR,CAREFUL,1719" } + (24..30).map { "$it,p2,VENDOR,CAREFUL,1835" }
                    ).toTypedArray(),
            ),
            scenario = "server-4",
        )
        assertEquals(Verdict.PASS, verdict("early_targets", passing), "the vendor alone no longer warns in server-4")
    }

    @Test
    fun aRoleWithoutClimbMinHasNoClimb() {
        val header = "day,actor,role,style,net_flow"
        val vendor = SeedTables(
            30,
            daily = daily(
                header,
                *((1..7).map { "$it,p1,VENDOR,CAREFUL,1000" } + (24..30).map { "$it,p1,VENDOR,CAREFUL,1200" })
                    .toTypedArray(),
            ),
        )
        // 1.2x would fail a 2.5x climb; the vendor has none.
        assertEquals(Verdict.PASS, verdict("early_targets", vendor))
        assertTrue("climb" !in measured("early_targets", vendor))
    }

    @Test
    fun theVendorHasEarlyTargetsOfItsOwn() {
        val header = "day,actor,role,style,net_flow"
        fun seed(week1: Int, lastWeek: Int) = SeedTables(
            30,
            daily = daily(
                header,
                *(
                    (1..7).map { "$it,p1,VENDOR,CAREFUL,$week1" } +
                        (24..30).map { "$it,p1,VENDOR,CAREFUL,$lastWeek" }
                    ).toTypedArray(),
            ),
        )
        // CTL-840 (PO on PR #228 Q1): week 1 700..1200, days 24-30 1200..1800, ±20% of the median role a day (P1,515).
        // CTL-836's solo vendor (P932, P1,467) failed the farmer-shaped bands and passes these.
        assertPassAndWarn("early_targets", seed(932, 1_467), seed(932, 2_000))
        assertEquals(Verdict.PASS, verdict("early_targets", seed(700, 1_800)), "the bands' ends are inside")
        assertEquals(Verdict.PASS, verdict("early_targets", seed(1_200, 1_200)), "the bands' other ends are inside")
        assertEquals(Verdict.WARN, verdict("early_targets", seed(699, 1_467)), "below week 1's bottom")
        assertEquals(Verdict.WARN, verdict("early_targets", seed(1_201, 1_467)), "above week 1's top")
        assertEquals(Verdict.WARN, verdict("early_targets", seed(932, 1_199)), "below days 24-30's bottom")
        assertEquals(Verdict.WARN, verdict("early_targets", seed(932, 1_801)), "above days 24-30's top")
    }

    @Test
    fun skillPace() {
        val actors = "actor,role,style,year,season,core_xp"
        val farmer =
            rows(
                "$actors\np1,FARMER,CAREFUL,1,DRY,1000\np1,FARMER,CAREFUL,1,RAINY,1900\np1,FARMER,CAREFUL,1,TYPHOON,2800",
            )
        fun seed(level5: Int, level8: Int, actorRows: List<Map<String, String>> = farmer) = SeedTables(
            200,
            actors = actorRows,
            milestones = rows(
                "day,actor,kind,what\n$level5,p1,SKILL_LEVEL,farming 5\n$level8,p1,SKILL_LEVEL,farming 8",
            ),
        )
        assertPassAndWarn("skill_pace", seed(30, 170), seed(20, 170))
        // A Farmer whose wet seasons earn half the Dry season's XP warns too.
        val dryHeavy =
            rows(
                "$actors\np1,FARMER,CAREFUL,1,DRY,1000\np1,FARMER,CAREFUL,1,RAINY,1500\np1,FARMER,CAREFUL,1,TYPHOON,2000",
            )
        assertEquals(Verdict.WARN, verdict("skill_pace", seed(30, 170, dryHeavy)))
    }

    @Test
    fun townPaceWaitsForItsRule() {
        val anything = SeedTables(672, actors = rows("actor,style\np1,CAREFUL"))
        assertEquals(Verdict.NA, verdict("town_pace", anything))
    }

    @Test
    fun aiFairComparesANeighborWithACarefulHumanOfTheSameRole() {
        // Two seasons each: the farmer neighbor's run income against the human farmer's; the vendor has no pair.
        fun seed(human: Int, neighbor: Int) = SeedTables(
            448,
            actors = rows(
                "actor,kind,role,style,income\n" +
                    "p1,HUMAN,FARMER,CAREFUL,$human\np1,HUMAN,FARMER,CAREFUL,$human\n" +
                    "p5,NEIGHBOR,FARMER,CAREFUL,$neighbor\np5,NEIGHBOR,FARMER,CAREFUL,$neighbor\n" +
                    "p2,NEIGHBOR,VENDOR,CAREFUL,99999",
            ),
        )
        assertEquals(Verdict.PASS, verdict("ai_fair", seed(1_000, 1_150))) // +15%
        assertEquals(Verdict.PASS, verdict("ai_fair", seed(1_000, 850))) // −15%
        assertEquals(Verdict.WARN, verdict("ai_fair", seed(1_000, 1_200)))
        assertEquals(Verdict.WARN, verdict("ai_fair", seed(1_000, 700)))
        // No role with both a careful human and a neighbor: nothing to compare.
        val noPair = SeedTables(448, actors = rows("actor,kind,role,style,income\np1,HUMAN,FARMER,CAREFUL,1"))
        assertEquals(Verdict.NA, verdict("ai_fair", noPair))
    }

    @Test
    fun steadyProgress() {
        val header = "actor,style,income"
        fun seed(vararg income: Int) = SeedTables(
            448,
            actors = rows(
                header + "\n" + income.joinToString("\n") {
                    "p1,CAREFUL,$it"
                },
            ),
        )
        // Typhoon (the 3rd season) may dip; year 2 is compared with year 1, season by season.
        assertPassAndWarn(
            "steady_progress",
            seed(100, 200, 50, 250, 110, 210, 60, 260),
            seed(100, 200, 50, 250, 90, 210, 60, 260),
        )
        assertEquals(1, CheckRules.SteadyProgress.drops(listOf(100.0, 90.0)))
    }

    @Test
    fun theRoleChecksMeasureOperatingIncome() {
        // CTL-501: purchases of wants and assets (the house, animals bought) stay out of the role checks; upkeep
        // (land tax) stays in. Season 2 buys the house and restocks the coop: income 200 - 25,000 - 960.
        val header = "actor,role,style,income,flow_upgrades,flow_animals,flow_land_tax,active_hours"
        val house = "p1,FARMER,CAREFUL,${200 - 25_000 - 960},-25000,-960,-50,10"
        val seed = SeedTables(
            224,
            actors = rows("$header\np1,FARMER,CAREFUL,100,0,0,0,10\n$house\np2,VENDOR,CAREFUL,150,0,0,0,10"),
        )
        assertEquals(200.0, rows("$header\n$house").single().operatingIncome())
        // CTL-704 (the PO's answer on #181): the quarry pass is an asset too, out of operating income.
        val pass = rows("income,flow_permits,quarry_pass\n${200 - 1_000},-1000,-1000").single()
        assertEquals(200.0, pass.operatingIncome())
        assertEquals(Verdict.PASS, verdict("no_losing_role", seed))
        assertEquals(Verdict.PASS, verdict("steady_progress", seed))
        // The same season with only running costs that big is a loss and a drop.
        val lost = SeedTables(
            224,
            actors = rows("$header\np1,FARMER,CAREFUL,100,0,0,0,10\np1,FARMER,CAREFUL,-25760,0,0,-50,10"),
        )
        assertEquals(Verdict.WARN, verdict("no_losing_role", lost))
        assertEquals(Verdict.WARN, verdict("steady_progress", lost))
        assertTrue("operating income" in book.checks.single { it.id == "roles_even" }.note)
    }

    @Test
    fun lookForward() {
        fun seed(vararg days: Int) = SeedTables(
            224,
            actors = rows("actor,style\np1,CAREFUL"),
            milestones = rows("day,actor,kind,what\n" + days.joinToString("\n") { "$it,p1,SKILL_LEVEL,farming $it" }),
        )
        val everyWeek = (1..32).map { it * 7 }.toIntArray()
        assertPassAndWarn("look_forward", seed(*everyWeek), seed(*everyWeek.filter { it !in 50..100 }.toIntArray()))
        assertEquals(listOf(5.0, 5.0, 18.0), CheckRules.LookForward.gaps(listOf(5, 10, 10), 28))
    }

    @Test
    fun choicesMatterAndCasualWelcome() {
        val header = "day,actor,role,style,net_worth"
        fun seed(day: Int, careful: Int, other: String, otherWorth: Int) = SeedTables(
            day,
            daily = daily(header, "$day,p1,FARMER,CAREFUL,$careful", "$day,p2,FARMER,$other,$otherWorth"),
        )
        assertPassAndWarn("choices_matter", seed(336, 10_000, "GREEDY", 8_000), seed(336, 10_000, "GREEDY", 6_000))
        assertPassAndWarn("casual_welcome", seed(112, 10_000, "CASUAL", 6_000), seed(112, 10_000, "CASUAL", 4_000))
        assertEquals(Verdict.NA, verdict("choices_matter", seed(112, 10_000, "GREEDY", 1)))
    }

    /** [seed]'s tables with a storms-off twin earning ₱[perDay] every day of [days] (CTL-837). */
    private fun withSteadyTwin(seed: SeedTables, days: Int, perDay: Int = 100, actor: String = "p1") = SeedTables(
        seed.days,
        daily = seed.daily,
        twin = SeedTables(
            seed.days,
            daily = daily("day,actor,style,income", *(1..days).map { "$it,$actor,CAREFUL,$perDay" }.toTypedArray()),
        ),
    )

    @Test
    fun badLuck() {
        val header = "day,actor,style,income,landfall"

        // 28 good days at P100, then a storm, then [after]; the same seed with no storm earns P100 every day.
        fun seed(vararg after: Int) = withSteadyTwin(
            SeedTables(
                40,
                daily = daily(
                    header,
                    *(
                        (1..28).map { "$it,p1,CAREFUL,100," } +
                            after.mapIndexed { i, income ->
                                "${29 + i},p1,CAREFUL,$income,${if (i == 0) "STORM" else ""}"
                            }
                        )
                        .toTypedArray(),
                ),
            ),
            days = 28 + after.size,
        )
        // 1.5 good days lost passes; 3.5 warns (≤ 2.0).
        assertPassAndWarn("bad_luck", seed(0, 50, 100, 100), seed(0, 0, 0, 50, 100))
        // Back within a week (CTL-837): the 7th day short by 0.30 of a good day passes, by 0.50 warns (≤ 0.33).
        assertPassAndWarn(
            "bad_luck",
            seed(100, 100, 100, 100, 100, 100, 70, 100),
            seed(100, 100, 100, 100, 100, 100, 50, 100),
        )
        val short = CheckRules.BadLuck.roleCosts(listOf(seed(100, 100, 100, 100, 100, 100, 50, 100)), 7).single()
        assertEquals(0.5, short.lastDay!!, 1e-9)
        assertEquals(0.5, short.storms!!, 1e-9)
        // Without a storms-off twin there is nothing to read the storm against.
        assertEquals(Verdict.NA, verdict("bad_luck", SeedTables(40, daily = seed(0, 0, 0, 50, 100).daily)))
    }

    @Test
    fun aStormReadsAgainstTheSameSeedWithNoStorm() {
        // CTL-837 (PO decision on PR #232): a farmer's lean season comes both ways (₱40 a day from day 40). The storm
        // run's typhoon on day 40 costs nothing the twin didn't lose too: 0, though CTL-831's calm weeks (the 28
        // days before were ₱100) read the lean week as harm. The worst role is what the check reads.
        val header = "day,actor,role,style,income,landfall"
        fun lean(day: Int) = if (day >= 40) 40 else 100
        fun farmer(landfall: Int?, income: (Int) -> Int) = SeedTables(
            50,
            daily = daily(
                header,
                *(1..50).map { day ->
                    "$day,p1,FARMER,CAREFUL,${income(day)},${if (day == landfall) "SUPER_TYPHOON" else ""}"
                }.toTypedArray(),
            ),
        )
        val storm = farmer(landfall = 40, ::lean)
        val seed = SeedTables(50, daily = storm.daily, twin = farmer(landfall = null, ::lean))
        val cost = CheckRules.BadLuck.roleCosts(listOf(seed), recoverDays = 7).single()
        assertEquals("FARMER", cost.role)
        assertEquals(1, cost.windows)
        assertEquals(0.0, cost.superTyphoon!!, 1e-9)
        assertEquals(null, cost.storms)
        assertEquals(0.0, cost.lastDay!!, 1e-9)
        assertEquals(Verdict.PASS, verdict("bad_luck", seed))
        assertTrue(CheckRules.BadLuck.windows(storm, recoverDays = 7).single().excess(superTyphoon = true)!! > 3.0)
        // The same storm that also takes the field (₱0 for four days) costs 4 of the twin's good days (₱100): warns.
        val flattened = farmer(landfall = 40) { day -> if (day in 40..43) 0 else lean(day) }
        val hit = SeedTables(50, daily = flattened.daily, twin = seed.twin)
        assertEquals(1.6, CheckRules.BadLuck.roleCosts(listOf(hit), recoverDays = 7).single().superTyphoon!!, 1e-9)
    }

    @Test
    fun aStormIsMeasuredOnOperatingIncomeNetOverTheWindow() {
        // CTL-829: a hand-made storm for one butcher earning ₱100 a good day. In the 7 days from landfall it earns
        // 0, 50, 100, 100, 100, 200, 100 = ₱650 of operating income, ₱50 short of 7 good days: a loss of 0.5 good days.
        // On those days it also buys feed in bulk (held, CTL-515), a piglet (an asset) and pays the season's plot rent,
        // ₱4,750 of cash out that raw income counted as 47.5 good days lost.
        val header = "day,actor,style,income,landfall,flow_feed_and_seed,inputs_kept,flow_animals,plot_rent,flow_rent"
        val seed = SeedTables(
            40,
            daily = daily(
                header,
                *(
                    (1..28).map { "$it,p1,CAREFUL,100,,0,0,0,0,0" } +
                        listOf(
                            "29,p1,CAREFUL,0,TYPHOON,0,0,0,0,0",
                            "30,p1,CAREFUL,50,,0,0,0,0,0",
                            "31,p1,CAREFUL,-900,,-1000,1000,0,0,0",
                            "32,p1,CAREFUL,-900,,0,0,-1000,0,0",
                            "33,p1,CAREFUL,-2650,,0,0,0,-2750,-2750",
                            "34,p1,CAREFUL,200,,0,0,0,0,0",
                            "35,p1,CAREFUL,100,,0,0,0,0,0",
                        )
                    ).toTypedArray(),
            ),
        )
        val actor = CheckRules.BadLuck.windows(seed, recoverDays = 7).single()
        assertEquals(0.5, actor.storms.getValue("TYPHOON").single().loss, 1e-9)
        assertEquals(0.5, actor.excess(superTyphoon = false)!!, 1e-9)
        assertEquals(false, actor.notBack())
        // Against a twin earning ₱100 a day (CTL-837) it reads the same 0.5.
        val twinned = withSteadyTwin(seed, days = 35)
        assertEquals(0.5, CheckRules.BadLuck.roleCosts(listOf(twinned), recoverDays = 7).single().storms!!, 1e-9)
        assertEquals(Verdict.PASS, verdict("bad_luck", twinned))
        // A day below the good day is made up by a better one in the window: 0 then 200 is no loss.
        assertEquals(200.0, seed.daily.single { it.dayNumber == 34 }.stormWindowIncome())
        assertEquals(100.0, seed.daily.single { it.dayNumber == 33 }.stormWindowIncome())
    }

    @Test
    fun aBillInAStormWindowIsNotStormLoss() {
        // The window checks leave scheduled upkeep out (CTL-407): the season's land tax and a repair on the third day
        // after landfall are a known bill, not storm harm. Before upkeep that day earns ₱100, so the loss is 1.5 days.
        val header = "day,actor,style,income,flow_land_tax,flow_repairs,landfall"
        fun seed(landTax: Int, repairs: Int) = SeedTables(
            40,
            daily = daily(
                header,
                *(
                    (1..28).map { "$it,p1,CAREFUL,100,0,0," } +
                        listOf(
                            "29,p1,CAREFUL,0,0,0,STORM",
                            "30,p1,CAREFUL,50,0,0,",
                            "31,p1,CAREFUL,-560,$landTax,$repairs,",
                            "32,p1,CAREFUL,100,0,0,",
                        )
                    ).toTypedArray(),
            ),
        )
        assertEquals(Verdict.PASS, verdict("bad_luck", withSteadyTwin(seed(landTax = -600, repairs = -60), days = 32)))
        // The same ₱560 loss that isn't a bill is storm loss and still warns.
        assertEquals(Verdict.WARN, verdict("bad_luck", withSteadyTwin(seed(landTax = 0, repairs = 0), days = 32)))
    }

    @Test
    fun cropInsuranceIsUpkeepItsPayoutIsIncome() {
        // CTL-843: the premium is a bill on a known day, out of the window income; the payout counts as income.
        val header = "day,actor,style,income,flow_land_tax,flow_repairs,flow_insurance_premium,flow_insurance_payout"
        val rows = daily(header, "1,p1,CAREFUL,-260,0,0,-360,0", "2,p1,CAREFUL,900,0,0,0,800")
        assertEquals(100.0, rows[0].stormWindowIncome())
        assertEquals(900.0, rows[1].stormWindowIncome())
        assertEquals(-260.0, rows[0].operatingIncome())
    }

    @Test
    fun aStormReadsOnlyWhatItCostsBeyondOrdinarySwings() {
        // CTL-831: a farmer whose income repeats every 28 days (₱0 one day, ₱200 fourteen days on, ₱100 the rest), so
        // every good day (the 28 days' mean) is ₱100 and a calm week holding the ₱0 day loses 1.0 good day: 8 of its
        // 43 calm weeks, so their p90 is 1.0. A storm on day 78 earns 0, 0, 50, 100, 100, 100, 100 (2.5 good days
        // short): the farmer reads 2.5 − 1.0 = 1.5.
        val header = "day,actor,role,style,income,landfall"
        fun pattern(day: Int) = when ((day - 1) % 28) {
            0 -> 0
            14 -> 200
            else -> 100
        }
        val storm = listOf(0, 0, 50, 100, 100, 100, 100)
        val farmer = SeedTables(
            84,
            daily = daily(
                header,
                *(1..84).map { day ->
                    val income = if (day >= 78) storm[day - 78] else pattern(day)
                    "$day,p1,FARMER,CAREFUL,$income,${if (day == 78) "TYPHOON" else ""}"
                }.toTypedArray(),
            ),
        )
        val actor = CheckRules.BadLuck.windows(farmer, recoverDays = 7).single()
        assertEquals(43, actor.calm.size)
        assertEquals(1.0, percentile(actor.calm.map { it.loss }, 90.0)!!, 1e-9)
        assertEquals(2.5, actor.storms.getValue("TYPHOON").single().loss, 1e-9)
        assertEquals(1.5, actor.excess(superTyphoon = false)!!, 1e-9)
        assertEquals(null, actor.excess(superTyphoon = true))
        assertEquals(1.5, CheckRules.BadLuck.excessOf(listOf(2.5), List(9) { 0.0 } + listOf(1.0, 1.0)))
    }

    @Test
    fun aGapBetweenBatchesIsNotStormLoss() {
        // CTL-831 (PR #220 Q3): a butcher selling ₱50 of eggs a day and ₱2,200 of pork every 22 days. 15 of every 22
        // weeks hold no pork day; that is its ordinary swing, so a storm in a gap between batches costs nothing.
        val header = "day,actor,role,style,income,landfall"
        fun butcher(landfall: Int?, harm: (Int) -> Int?) = SeedTables(
            200,
            daily = daily(
                header,
                *(1..200).map { day ->
                    val income = harm(day) ?: (50 + if (day % 22 == 0) 2_200 else 0)
                    "$day,p1,BUTCHER,CAREFUL,$income,${if (day == landfall) "TYPHOON" else ""}"
                }.toTypedArray(),
            ),
        )
        // No storm: nothing to read.
        val calm = butcher(landfall = null) { null }
        assertEquals(null, CheckRules.BadLuck.windows(calm, recoverDays = 7).single().excess(superTyphoon = false))
        assertEquals(Verdict.NA, verdict("bad_luck", calm))
        // A storm on day 157, between the pork days 154 and 176, that harms nothing reads 0.
        val gap = CheckRules.BadLuck.windows(butcher(landfall = 157) { null }, recoverDays = 7).single()
        assertEquals(0.0, gap.excess(superTyphoon = false)!!, 1e-9)
        // A storm on day 154 that kills the pig ready that day (no pork) and upsets the hens (no eggs that day and the
        // three after) reads more than the butcher's ordinary weeks.
        val killed = butcher(landfall = 154) { day -> if (day in 154..157) 0 else null }
        val pig = CheckRules.BadLuck.windows(killed, recoverDays = 7).single()
        assertTrue(pig.excess(superTyphoon = false)!! > 0.0)
    }

    @Test
    fun idleSafe() {
        val header = "day,actor,style,debt,income"
        assertPassAndWarn(
            "idle_safe",
            SeedTables(14, daily = daily(header, "1,p1,IDLE,0,50", "2,p1,IDLE,0,-10")),
            SeedTables(14, daily = daily(header, "1,p1,IDLE,0,50", "2,p1,IDLE,100,-10")),
        )
    }

    @Test
    fun tycoonPace() {
        val header = "day,actor,style,net_worth"
        fun seed(day: Int) = SeedTables(400, daily = daily(header, "1,p1,CAREFUL,0", "$day,p1,CAREFUL,1000000"))
        assertPassAndWarn("tycoon_pace", seed(336), seed(150))
        // Not reached by the end of the band: warns; a run too short to tell: n/a.
        assertEquals(Verdict.WARN, verdict("tycoon_pace", SeedTables(400, daily = daily(header, "1,p1,CAREFUL,0"))))
        assertEquals(Verdict.NA, verdict("tycoon_pace", SeedTables(112, daily = daily(header, "1,p1,CAREFUL,0"))))
    }

    @Test
    fun phoneSessions() {
        val header = "day,actor,style,year,season,actions"
        assertPassAndWarn(
            "phone_sessions",
            SeedTables(
                3,
                daily = daily(header, "1,p1,CAREFUL,1,DRY,100", "2,p1,CAREFUL,1,DRY,200", "3,p1,CAREFUL,1,DRY,120"),
            ),
            SeedTables(
                3,
                daily = daily(header, "1,p1,CAREFUL,1,DRY,160", "2,p1,CAREFUL,1,DRY,200", "3,p1,CAREFUL,1,DRY,120"),
            ),
        )
    }

    /** [header]'s farmer p1 (careful) at [perDay] every day of 40, as the events-off twin of an event test. */
    private fun eventTwin(header: String, perDay: Int, extra: String = "") = SeedTables(
        40,
        daily = daily(header, *(1..40).map { "$it,p1,FARMER,CAREFUL,$perDay$extra" }.toTypedArray()),
    )

    @Test
    fun eventIncome() {
        // A 14-day drought from day 5: each careful actor's net over days 5..25 (its days and the 7 after it).
        val drought = rows("kind,start_day,end_day,strength,item,affected\nDROUGHT,5,18,20,,")
        val header = "day,actor,role,style,income"
        // The events-off twin earns +10 a day: +210 over the window, so every window here is judged (CTL-845).
        val twin = eventTwin(header, 10)
        fun seed(lastDays: Int, events: List<Map<String, String>> = drought, eventTwin: SeedTables? = twin) =
            SeedTables(
                40,
                daily = daily(
                    header,
                    *(
                        (1..40).map { "$it,p1,FARMER,CAREFUL,${if (it > 18) lastDays else -10}" } +
                            (1..40).map { "$it,p2,WORKER,CASUAL,-1000" }
                        ).toTypedArray(),
                ),
                events = events,
                eventTwin = eventTwin,
            )
        // 14 days at -10 then 7 at +30 is +70: a pass; at +10 it is -70: a warning. The casual worker doesn't count,
        // nor do the days after the window (26..40 at -10 would sink it).
        assertPassAndWarn("event_income", seed(30), seed(10))
        assertEquals(Verdict.NA, verdict("event_income", SeedTables(40, daily = seed(30).daily, eventTwin = twin)))
        // No events-off twin: nothing to read the event against (a sweep), n/a.
        assertEquals(Verdict.NA, verdict("event_income", seed(10, eventTwin = null)))
        // A player a disease affects can't sell its meat: the check stays strict (a warning), and the "unaffected"
        // measure and the detail show it is only that player.
        val affected = seed(10, rows("kind,start_day,end_day,strength,item,affected\nANIMAL_DISEASE,5,18,40,pork,p1"))
        assertEquals(Verdict.WARN, verdict("event_income", affected))
        val spec = book.checks.single { it.id == "event_income" }
        val measured = runChecks(listOf(affected), CheckBook(listOf(spec))).single().measured
        assertTrue("(affected)" in measured, measured)
    }

    @Test
    fun eventIncomeReadsTheEventsOffTwin() {
        // CTL-845 (PO decision): a festival boom on day 5, its window days 5..12. The butcher sells pork on day 13,
        // so its window nets -80 (8 days at -10) in the event run, and in the twin when the twin has the same rhythm.
        val boom = rows("kind,start_day,end_day,strength,item,affected\nFESTIVAL_BOOM,5,5,30,,")
        val header = "day,actor,role,style,income"
        fun butcher(perDay: Int) = daily(header, *(1..40).map { "$it,p1,BUTCHER,CAREFUL,$perDay" }.toTypedArray())
        fun seed(twinPerDay: Int) = SeedTables(
            40,
            daily = butcher(-10),
            events = boom,
            eventTwin = SeedTables(40, daily = butcher(twinPerDay)),
        )
        // The twin loses the same days too (-80, or worse): the role's rhythm, not the event's harm: a pass, and the
        // detail names it as report only.
        assertEquals(Verdict.PASS, verdict("event_income", seed(-10)))
        assertEquals(Verdict.PASS, verdict("event_income", seed(-20)))
        val spec = book.checks.single { it.id == "event_income" }
        val measured = runChecks(listOf(seed(-10)), CheckBook(listOf(spec))).single().measured
        assertTrue("the twin loses too (report only): festival_boom butcher" in measured, measured)
        // Only the event run loses (the twin earns +5 a day, +40): the event's harm, a warning naming it.
        assertEquals(Verdict.WARN, verdict("event_income", seed(5)))
        val harmed = runChecks(listOf(seed(5)), CheckBook(listOf(spec))).single().measured
        assertTrue("losing: festival_boom butcher" in harmed, harmed)
        // The twin at exactly ₱0 over the window also loses (the band is "> ₱0"): rhythm, a pass.
        assertEquals(Verdict.PASS, verdict("event_income", seed(0)))
    }

    @Test
    fun eventIncomeReadsTheTwinTwoDaysEitherWay() {
        // PO decision on PR #242: the twin is read ±2 days. A festival boom on day 5, its window days 5..12. The
        // butcher sells a pork batch (+200) on day 13 in the event run, just after the window, so its window nets -80.
        // In the twin the same batch comes earlier, inside the window: 2 days earlier is the role's rhythm (the twin's
        // window 3..10 misses it and loses too), 3 days earlier is the event's harm (every window 3..10 to 7..14 has it).
        val boom = rows("kind,start_day,end_day,strength,item,affected\nFESTIVAL_BOOM,5,5,30,,")
        val header = "day,actor,role,style,income"
        fun butcher(porkDay: Int) = daily(
            header,
            *(1..40).map { "$it,p1,BUTCHER,CAREFUL,${if (it == porkDay) 200 else -10}" }.toTypedArray(),
        )
        fun seed(twinPorkDay: Int) = SeedTables(
            40,
            daily = butcher(13),
            events = boom,
            eventTwin = SeedTables(40, daily = butcher(twinPorkDay)),
        )
        assertEquals(Verdict.PASS, verdict("event_income", seed(13)))
        assertEquals(Verdict.PASS, verdict("event_income", seed(12)))
        assertEquals(Verdict.PASS, verdict("event_income", seed(11)))
        assertEquals(Verdict.WARN, verdict("event_income", seed(10)))
    }

    @Test
    fun aBillInAnEventWindowIsNotEventLoss() {
        // The drought of [eventIncome], with the season's land tax and a repair (₱660) on day 20, inside its window.
        // Before upkeep the window nets +70 as before: a pass. The same ₱660 that isn't a bill sinks it to -590.
        val drought = rows("kind,start_day,end_day,strength,item,affected\nDROUGHT,5,18,20,,")
        val header = "day,actor,role,style,income,flow_land_tax,flow_repairs"
        fun seed(landTax: Int, repairs: Int) = SeedTables(
            40,
            daily = daily(
                header,
                *(1..40).map {
                    when {
                        it == 20 -> "$it,p1,FARMER,CAREFUL,-630,$landTax,$repairs"
                        it > 18 -> "$it,p1,FARMER,CAREFUL,30,0,0"
                        else -> "$it,p1,FARMER,CAREFUL,-10,0,0"
                    }
                }.toTypedArray(),
            ),
            events = drought,
            eventTwin = eventTwin("day,actor,role,style,income,flow_land_tax,flow_repairs", 10, ",0,0"),
        )
        assertEquals(Verdict.PASS, verdict("event_income", seed(landTax = -600, repairs = -60)))
        assertEquals(Verdict.WARN, verdict("event_income", seed(landTax = 0, repairs = 0)))
    }

    @Test
    fun eventRecovery() {
        val events = rows("kind,start_day,end_day,strength,item\nFESTIVAL_BOOM,5,7,50,")
        fun seed(backOn: Int) = SeedTables(
            40,
            events = events,
            prices = rows(
                "day,good,price_to_base\n" +
                    (1..40).joinToString("\n") { day -> "$day,rice,${if (day in 5 until backOn) 1.6 else 1.0}" },
            ),
        )
        // Back in band on day 12 (5 days after the end): a pass; on day 30: a warning; an event too late to tell: n/a.
        assertPassAndWarn("event_recovery", seed(12), seed(30))
        val late = rows("kind,start_day,end_day,strength,item\nFESTIVAL_BOOM,35,37,50,")
        assertEquals(Verdict.NA, verdict("event_recovery", SeedTables(40, events = late, prices = seed(12).prices)))
    }

    @Test
    fun wantsUpkeep() {
        // Year 2 on: a careful farmer earns ₱1,000 a day before spending and spends some of it on wants and upkeep.
        val header = "day,year,actor,role,style,income,flow_upgrades,flow_repairs,flow_land_tax"
        fun seed(upgrades: Int) = SeedTables(
            400,
            daily = daily(
                header,
                // Year 1 doesn't count: a whole year of income with nothing bought would sink it.
                "1,1,p1,FARMER,CAREFUL,100000,0,0,0",
                "113,2,p1,FARMER,CAREFUL,${1_000 - upgrades - 100},-$upgrades,-40,-60",
                "114,2,p2,WORKER,CASUAL,1000,0,0,0",
            ),
        )
        // ₱300 + ₱100 of ₱1,000 is 40%: a pass; ₱200 + ₱100 is 30%: a warning. The casual worker doesn't count.
        assertPassAndWarn("wants_upkeep", seed(300), seed(200))
        assertEquals(Verdict.NA, verdict("wants_upkeep", SeedTables(100, daily = seed(300).daily.take(1))))
    }

    @Test
    fun wantsUpkeepDetailReadsTheWholeRunAndTheHouseYears() {
        // CTL-884: the judged year-2 reading stays; the detail adds the whole run (year 1 too) and the house years.
        val header = "day,year,actor,role,style,income,flow_upgrades,flow_repairs,flow_land_tax"
        val seed = SeedTables(
            400,
            daily = daily(
                header,
                "1,1,p1,FARMER,CAREFUL,600,-400,0,0",
                "113,2,p1,FARMER,CAREFUL,500,-400,-40,-60",
            ),
            actors = rows("actor,role,style\np1,FARMER,CAREFUL\np2,WORKER,CAREFUL"),
            milestones = rows("day,actor,kind,what\n20,p1,UPGRADE,house_upgrade_1\n130,p1,UPGRADE,house_upgrade_2"),
        )
        val only = CheckBook(listOf(book.checks.single { it.id == "wants_upkeep" }))
        // Year 2: ₱500 spent of ₱1,000; the whole run: ₱900 of ₱2,000.
        assertEquals(
            "lowest 50%; farmer 50%; whole run: farmer 45%; house 1 / 2 bought in year: farmer 1 / 2, worker – / –",
            runChecks(listOf(seed), only).single().measured,
        )
    }

    @Test
    fun playerTrade() {
        val header = "year,season,actor,flow_town_buyers,flow_wholesale_sell,flow_animal_sales,flow_player_to_player," +
            "flow_board_purchases"
        fun seed(traded: Int) = SeedTables(
            336,
            actors = rows(
                header + "\n" + listOf(
                    // Seasons 1 and 2 don't count: a season of nothing but trade would lift it.
                    "1,DRY,p1,0,0,0,50000,0",
                    "1,RAINY,p2,0,0,0,0,-50000",
                    // From season 3: ₱1,000 of goods sold, [traded] of it to another player.
                    "1,TYPHOON,p1,0,${800 - traded},0,$traded,0",
                    "1,TYPHOON,p2,200,0,0,0,-$traded",
                ).joinToString("\n"),
            ),
        )
        // ₱150 of ₱1,000 is 15%: a pass; ₱100 is 10%: a warning.
        assertPassAndWarn("player_trade", seed(150), seed(100))
        val text = runChecks(listOf(seed(150)), CheckBook(listOf(book.checks.single { it.id == "player_trade" })))
            .single().measured
        assertEquals("15.0%; P150 traded", text)
        assertEquals(Verdict.NA, verdict("player_trade", SeedTables(56, actors = seed(150).actors.take(2))))
        // CTL-521: kept to compare with Inputs from players, without a verdict of its own.
        assertTrue(book.checks.single { it.id == "player_trade" }.reportOnly)
    }

    @Test
    fun playerTradeSplitsContractsIntoCropsAndMeatAndEggs() {
        // From season 3: ₱200 traded, ₱100 of it a farmer's contract deliveries and ₱50 a butcher's (CTL-519).
        val seed = SeedTables(
            336,
            actors = rows(
                "year,season,actor,role,flow_town_buyers,flow_wholesale_sell,flow_animal_sales," +
                    "flow_player_to_player,contract_sales\n" +
                    "1,TYPHOON,p1,FARMER,0,400,0,120,100\n" +
                    "1,TYPHOON,p2,BUTCHER,0,400,0,80,50\n" +
                    "1,TYPHOON,p3,VENDOR,0,0,0,0,0",
            ),
        )
        val text = runChecks(listOf(seed), CheckBook(listOf(book.checks.single { it.id == "player_trade" })))
            .single().measured
        assertEquals("20.0%; P200 traded, 75% through contracts (crops 50%, meat and eggs 25%)", text)
    }

    @Test
    fun inputsFromPlayers() {
        val header = "year,season,actor,role,flow_wholesale_buy,flow_feed_and_seed,flow_board_purchases,flow_animals"
        fun seed(vararg season3: String) = SeedTables(
            336,
            actors = rows(
                header + "\n" + (
                    listOf(
                        // Seasons 1 and 2 don't count: a season of nothing but wholesale would sink it.
                        "1,DRY,p1,VENDOR,-50000,0,0,0",
                        "1,RAINY,p2,BUTCHER,0,-50000,0,0",
                    ) + season3
                    ).joinToString("\n"),
            ),
        )
        // A vendor buys 10 kg from a player and 30 kg wholesale at ₱20 a kg: 25%. A farmer's seeds and the
        // butcher's chicks aren't inputs bought for resale or feed.
        val vendor = seed("1,TYPHOON,p1,VENDOR,-600,0,-200,0", "1,TYPHOON,p3,FARMER,0,-900,0,0")
        val text = runChecks(listOf(vendor), CheckBook(listOf(book.checks.single { it.id == "inputs_from_players" })))
            .single().measured
        assertEquals("25.0% ✗; P200 from players (vendor 25%)", text)
        // The butcher's corn from a player and feed from the store count too: ₱200 + ₱600 of ₱800 + ₱1,200 is 40%.
        val both = seed(
            "1,TYPHOON,p1,VENDOR,-600,0,-200,0",
            "1,TYPHOON,p2,BUTCHER,0,-600,-600,-5000",
        )
        assertPassAndWarn("inputs_from_players", both, vendor)
        assertEquals(Verdict.NA, verdict("inputs_from_players", SeedTables(56, actors = vendor.actors.take(2))))
    }

    @Test
    fun aReportOnlyCheckIsMeasuredWithoutAVerdict() {
        val seed = SeedTables(112, goods = rows("good,avg_price_to_base\nrice,2.0"))
        val spec = book.checks.single { it.id == "price_stability" }
        val result = runChecks(listOf(seed), CheckBook(listOf(spec.copy(reportOnly = true)))).single()
        assertEquals(Verdict.REPORT, result.verdict)
        assertTrue("2.00×" in result.measured, result.measured)
        assertEquals("Checks: 0 passed, 0 warned, 0 n/a, 1 report only", checksSummary(listOf(result)))
        val none = SeedTables(112)
        assertEquals(
            Verdict.NA,
            runChecks(listOf(none), CheckBook(listOf(spec.copy(reportOnly = true)))).single().verdict,
        )
    }

    @Test
    fun everyCheckIsTheMedianOfTheSeeds() {
        val header = "good,avg_price_to_base"
        val bad = SeedTables(112, goods = rows("$header\nrice,2.0"))
        val good = SeedTables(112, goods = rows("$header\nrice,1.0"))
        assertEquals(Verdict.WARN, verdict("price_stability", bad, bad, good))
        assertEquals(Verdict.PASS, verdict("price_stability", bad, good, good))
        assertEquals(2.0, median(listOf(1.0, 2.0, 9.0)))
        assertEquals(1.5, median(listOf(1.0, 2.0)))
    }

    @Test
    fun aBandInTheFileChangesTheVerdictWithoutARebuild() {
        val seed = SeedTables(112, goods = rows("good,avg_price_to_base\nrice,1.3"))
        assertEquals(Verdict.PASS, runChecks(listOf(seed), book).first { it.spec.id == "price_stability" }.verdict)
        val file = Files.createTempFile("checks", ".json").toFile()
        file.writeText(CheckBooks.FILE.readText().replace(""""min": 0.7, "max": 1.4""", """"min": 0.7, "max": 1.2"""))
        val tighter = CheckBooks.load(file)
        assertEquals(Verdict.WARN, runChecks(listOf(seed), tighter).first { it.spec.id == "price_stability" }.verdict)

        file.writeText("""{ "checks": [ { "id": "no_such_check", "group": "x", "name": "x" } ] }""")
        val error = assertFailsWith<ScenarioException> { CheckBooks.load(file) }
        assertTrue("no_such_check" in error.message.orEmpty(), error.message)
    }

    @Test
    fun theReportPrintsEveryCheckAndASummary() {
        val runs = runWorld(Scenarios.named("solo"), seeds = 1, years = 1)
        val results = runChecks(runs.map(SeedTables::of), book)
        assertEquals(book.checks.map { it.id }, results.map { it.spec.id })
        val report = checksReport(results)
        book.checks.forEach { assertTrue(it.name in report, it.name) }
        val summary = checksSummary(results)
        assertTrue(report.trimEnd().endsWith(summary), report)
        assertTrue(Regex("""Checks: \d+ passed, \d+ warned, \d+ n/a(, \d+ report only)?""").matches(summary), summary)
    }
}
