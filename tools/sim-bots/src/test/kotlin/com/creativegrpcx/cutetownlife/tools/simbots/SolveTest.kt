package com.creativegrpcx.cutetownlife.tools.simbots

import com.creativegrpcx.cutetownlife.core.sim.Balance
import java.io.File
import java.nio.file.Files
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive

class SolveTest {
    private val solo = Scenarios.named("solo")

    /**
     * Solo as the brains played it before CTL-312: no purchase rule, and neighbors without a difficulty (no tier
     * mistakes, no savings), where this band is reachable. With both on, the vendor's week 1 moves (PR findings).
     */
    private val starter = solo.copy(
        actors = solo.actors.map { it.copy(difficulty = null) },
        overrides = mapOf("brainPurchaseRule" to JsonPrimitive(false)),
    )

    // 0..3 (CTL-802: the fisher's smaller catches leave the vendor's week 1 flat from 5 up, P954 at 5, P953 at 10).
    // 0..10 (CTL-611): with the board orders sized by the vendors' best day, the measure falls back a little from
    // 10 to 20 on this seed, so a wider range isn't monotone; the answer lies well inside.
    private val vendorWeek1 = SolveTarget("displayAllowance", "early_targets: vendor week 1", 0L..3L)

    /**
     * checks.json with the vendor's week 1 band as it was before CTL-840 (P400–P700), the solver's fixture: the real
     * band's middle (P950) sits on the measure's plateau (P943 at 5, P954 above), so no range crosses it cleanly.
     * Likewise the worker's days 24–30 band as it was before CTL-851 (P938–1,206): the real band's middle (P1,500) lies
     * beyond what foremanRate reaches in 0..600 (P1,389). These tests check the solver, not the bands.
     */
    private val fixtureBook = CheckBooks.FILE.readText().let { text ->
        val vendor = "\"VENDOR\": { \"week1\": [700, 1200],"
        val worker = "\"WORKER\": { \"week1\": [700, 1200], \"lastWeek\": [1200, 1800] }"
        check(vendor in text) { "checks.json's vendor band moved; update SolveTest's fixture" }
        check(worker in text) { "checks.json's worker band moved; update SolveTest's fixture" }
        CheckBooks.parse(
            "solve-fixture.json",
            text.replace(vendor, "\"VENDOR\": { \"week1\": [400, 700],")
                .replace(worker, "\"WORKER\": { \"week1\": [700, 1200], \"lastWeek\": [938, 1206] }"),
        )
    }

    /** The vendor's days 24–30 measure in [run]'s checks. */
    private fun measureVendor(overrides: Map<String, JsonElement>): Measure {
        val runs = runWorld(starter, seeds = 1, years = 1, overrides = starter.overrides + overrides)
        val spec = fixtureBook.checks.single { it.id == "early_targets" }
        return CheckRules.EarlyTargets.measures(runs.map(SeedTables::of), Band(spec.band))
            .single { it.name == "vendor week 1" }
    }

    @Test
    fun bisectionFindsTheMiddleOfAMonotoneToyCheckWithinOneStep() {
        // 3x + 1 is 50 at x = 16.33: the answer is 16 or 17.
        val rising = assertIs<Bisected.Found>(bisect(0L..100L, target = 50.0) { 3.0 * it + 1 })
        assertTrue(abs(rising.value - 16.33) <= 1, "${rising.value}")
        assertEquals(16, rising.value) // 49 is nearer 50 than 52
        // Falling works the same way, and a value that hits the target exactly is taken.
        assertEquals(Bisected.Found(25, 50.0), bisect(0L..100L, target = 50.0) { 100.0 - 2 * it })
        // A one-sided band aims for its edge, and the end inside the band wins.
        assertEquals(30.0, aim(Double.NEGATIVE_INFINITY..30.0))
        assertEquals(2_150.0, aim(1_800.0..2_500.0))
        val inside = assertIs<Bisected.Found>(bisect(0L..10L, 30.5, inBand = { it <= 30.5 }) { 10.0 * it })
        assertEquals(3, inside.value)
    }

    @Test
    fun aNonMonotoneOrOutOfRangeCaseStopsWithAClearMessage() {
        val notMonotone = assertIs<Bisected.Stopped>(bisect(0L..80L, target = 1_500.0) { (it - 50.0) * (it - 50.0) })
        assertTrue("not monotone" in notMonotone.reason, notMonotone.reason)
        val flat = assertIs<Bisected.Stopped>(bisect(0L..80L, target = 5.0) { 3.0 })
        assertTrue("doesn't move" in flat.reason, flat.reason)
        val short = assertIs<Bisected.Stopped>(bisect(0L..10L, target = 500.0) { it.toDouble() })
        assertTrue("out of range" in short.reason && "never reaches" in short.reason, short.reason)
        val blind = assertIs<Bisected.Stopped>(bisect(0L..10L, target = 5.0) { if (it == 10L) null else 1.0 })
        assertTrue("can't be measured at 10" in blind.reason, blind.reason)

        // The real thing: stall rent up to P40 can't bring the vendor's last week down to the middle of its band.
        val rentTarget = SolveTarget("stallRent", "early_targets: vendor days 24-30", 0L..40L)
        val rent = solve(solo, listOf(rentTarget), seeds = 1, years = 1)
        val answer = rent.answers.single()
        assertTrue(answer.stopped && answer.value == null, answer.line)
        assertTrue("stallRent can't solve early_targets vendor days 24–30: out of range" in answer.line, answer.line)
        // The healer's cap doesn't touch the vendor at all.
        val healer =
            solve(solo, listOf(SolveTarget("healerMaxFee", "early_targets: vendor days 24-30")), seeds = 1, years = 1)
        assertTrue("doesn't move the check" in healer.answers.single().line, healer.answers.single().line)
    }

    @Test
    fun aRealSolveConvergesAndItsValueIsInBandWithSet() {
        val result = solve(starter, listOf(vendorWeek1), seeds = 1, years = 1, book = fixtureBook)
        val answer = result.answers.single()
        val value = assertNotNull(answer.value, answer.line)
        assertTrue(value in 1L..5L, answer.line)
        assertTrue(
            answer.line.startsWith("displayAllowance = $value → early_targets vendor week 1 P"),
            answer.line,
        )
        assertTrue("band P400–P700, in band" in answer.line && answer.line.endsWith(" runs"), answer.line)
        assertTrue(result.tries.size in 3..10, "${result.tries.size} tries")

        // What the solve proposes, run with --set, lands in the band; the default is untouched.
        val command = WorldCommand.parse(
            listOf("world", "solo", "--set", "displayAllowance=$value"),
        )
        val measure = measureVendor(command.overrides)
        assertEquals(true, measure.inBand, "$measure")
        assertEquals(20, Balance.DEFAULT.displayAllowance)

        val dir = Files.createTempDirectory("solve").toFile()
        val lines = writeSolve(result, emptyMap(), dir).readLines()
        assertEquals("# overrides: {}", lines[0])
        assertEquals("# solve: displayAllowance for \"early_targets: vendor week 1\" in 0..3", lines[1])
        assertEquals("pass,tunable,value,check,measured,verdict", lines[2])
        assertEquals(result.tries.size, lines.size - 3)
        assertTrue(File(dir, "solve.csv").readText().contains("displayAllowance,$value,"))
    }

    @Test
    fun twoSolvesWithTheSameInputsGiveTheSameValue() {
        val first = solve(solo, listOf(vendorWeek1), seeds = 1, years = 1, book = fixtureBook)
        val second = solve(solo, listOf(vendorWeek1), seeds = 1, years = 1, book = fixtureBook)
        assertEquals(first.found, second.found)
        assertEquals(first.tries, second.tries)
    }

    @Test
    fun severalSolvesRunInOrderThenOnceMore() {
        // Up to ₱600: from ₱700 the worker neighbor can afford house upgrade 1 inside days 24-30 (CTL-407), so the
        // week's income falls again and the range has no single crossing.
        val worker = SolveTarget("foremanRate", "early_targets: worker days 24-30", 0L..600L)
        // Up to 10: from there a bigger stall's buy orders (CTL-501) hold more of week 1's cash on the board, so the
        // vendor's week 1 falls again (P951 at 10, P690 at 20) and 0..20 has no single crossing.
        val vendor = vendorWeek1
        // On [starter] (CTL-702): in solo with the purchase rule the fisher neighbor took the stand-in farmer's seat,
        // and the vendor's week 1 tops out at P521 over 0..10, short of the band's middle.
        val result = solve(starter, listOf(vendor, worker), seeds = 1, years = 1, book = fixtureBook)
        assertEquals(listOf("displayAllowance", "foremanRate"), result.answers.map { it.target.tunable })
        assertTrue(result.answers.none { it.stopped }, result.answers.joinToString { it.line })
        // The earlier target was solved a second time, with the worker's pay set.
        assertTrue(result.tries.any { it.pass == 2 && it.tunable == "displayAllowance" })
        assertTrue(result.tries.none { it.pass == 2 && it.tunable == "foremanRate" })
        // Each line of secondPass names a value that moved more than 5%; none is a failure.
        result.secondPass.forEach { assertTrue("more than 5%" in it, it) }
    }

    @Test
    fun theCommandLineTakesTargetsAndRefusesBadOnes() {
        val command = WorldCommand.parse(
            listOf(
                "world", "solo", "--solve", "displayAllowance", "--for", "early_targets: vendor week 1",
                "--in", "0..3", "--solve", "villageDemand.tomato", "--for", "Price stability: highest",
            ),
        )
        assertEquals(
            listOf(vendorWeek1, SolveTarget("villageDemand.tomato", "Price stability: highest")),
            command.solves,
        )
        fun fails(vararg args: String) =
            assertFailsWith<ScenarioException> { WorldCommand.parse(listOf("world", *args)) }
        assertTrue("needs --for" in fails("--solve", "stallRent").message.orEmpty())
        assertTrue("after a --solve" in fails("--for", "x").message.orEmpty())
        fails("--solve", "stallRent", "--for", "x", "--in", "9..3")
        fails("--solve", "stallRent", "--for", "x", "--sweep", "stallRent=1..3:1")

        // A map entry is a whole number on its own, and --set takes back the whole map.
        assertEquals(100, currentValue(Balance.DEFAULT, "villageDemand.tomato"))
        // Two entries of one map go in one --set, or the second would overwrite the first.
        val both = WorldCommand.setArguments(
            mapOf("villageDemand.tomato" to 140L, "villageDemand.rice" to 150L),
            emptyMap(),
        )
        assertEquals(1, both.size)
        assertTrue("\"tomato\":140" in both.single() && "\"rice\":150" in both.single(), both.single())
        assertTrue(
            WorldCommand.setArgument("villageDemand.tomato", 140, emptyMap()).let {
                it.startsWith("villageDemand={") && "\"tomato\":140" in it && "\"rice\":120" in it
            },
        )
        assertEquals(listOf(0L..200L, -40L..0L, 0L..10L), listOf(defaultRange(100), defaultRange(-20), defaultRange(0)))
    }

    @Test
    fun aSolveThatCantStartSaysWhy() {
        fun error(target: SolveTarget) =
            assertFailsWith<SolveException> { solve(solo, listOf(target), seeds = 1, years = 1) }.message.orEmpty()
        assertTrue("unknown tunable 'npcFill'" in error(SolveTarget("npcFill", "early_targets: vendor days 24-30")))
        assertTrue("isn't a whole number" in error(SolveTarget("villageDemand", "price_stability: highest")))
        assertTrue("no check 'nope'" in error(SolveTarget("stallRent", "nope")))
        val several = error(SolveTarget("stallRent", "early_targets"))
        assertTrue("several numbers" in several && "vendor days 24–30" in several, several)
        assertTrue("no number 'x'" in error(SolveTarget("stallRent", "early_targets: x")))
        assertTrue("no number to solve for" in error(SolveTarget("stallRent", "steady_progress")))
    }
}
