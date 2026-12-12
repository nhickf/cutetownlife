package com.creativegrpcx.cutetownlife.tools.simbots

import com.creativegrpcx.cutetownlife.core.ai.Table
import com.creativegrpcx.cutetownlife.core.ai.VendorBrain
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.DecodeResult
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.IncidentLevel
import com.creativegrpcx.cutetownlife.core.sim.MoneyFlow
import com.creativegrpcx.cutetownlife.core.sim.Politics
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.SaveCodec
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

class OverridesTest {
    private fun parse(vararg args: String) = WorldCommand.parse(listOf("world", *args))

    /** Units the vendor of a one-vendor world sold at its stall over [days] days, with [args] on the command line. */
    private fun vendorUnitsSold(vararg args: String, days: Int = 28): Long {
        val command = parse(*args)
        val world =
            World(listOf(ActorSpec(Kind.HUMAN, Role.VENDOR)), 1, Balance.DEFAULT.withOverrides(command.overrides))
        var sold = 0L
        world.play(days) { sold += it.state.lastNight!!.players.single().sales.sumOf { sale -> sale.sold } }
        return sold
    }

    @Test
    fun aHigherStallBuyerShareGivesTheVendorBotMoreSales() {
        // Since Design Review B2 a vendor showing less than the demand sells it all (the NPC vendors only fill the
        // gap), so its share of buyers is what its display allows: a bigger allowance shows, and sells, more.
        val normal = vendorUnitsSold()
        val biggerDisplay = vendorUnitsSold("--set", "displayAllowance=40")
        assertTrue(biggerDisplay > normal, "allowance 40: $biggerDisplay units, default 20: $normal")
    }

    @Test
    fun withoutOverridesTheWorldPlaysTheDefaults() {
        val command = parse("solo")
        assertEquals(emptyMap(), command.overrides)
        val run = runWorld(Scenarios.named("solo"), seeds = 1, years = 1).single()
        // The world runner turns the AI Chief off unless a scenario turns it on (CTL-932), incidents and politics off
        // (CTL-956), hauls off (CTL-1014), growing pains off (CTL-1024) and upkeep off (CTL-1030); every other number is the default.
        assertEquals(CHIEF_OFF, run.world.state.tunables)
        assertTrue(worldReport(listOf(run)).startsWith("Overrides: none\n"))
    }

    @Test
    fun setValuesAreJsonAndLaterOnesWin() {
        val file = Files.createTempFile("overrides", ".json").toFile()
        file.writeText("""{ "stallRent": 150, "maxLoan": 3000 }""")
        val command = parse(
            "solo",
            "--overrides",
            file.path,
            "--set",
            "stallRent=200",
            "--set",
            """villageDemand={"rice":150,"tomato":100,"eggplant":80,"cabbage":90,"corn":70}""",
        )
        val tunables = Balance.DEFAULT.withOverrides(command.overrides)
        assertEquals(200, tunables.stallRent)
        assertEquals(3_000, tunables.maxLoan)
        assertEquals(150, tunables.villageDemand.getValue("rice"))
    }

    @Test
    fun aScenarioCarriesItsOverridesAndTheCommandLineGoesOnTop() {
        val scenario = Scenarios.parse(
            "rich.json",
            """{ "name": "rich", "years": 1, "seeds": 1, "overrides": { "farmerStartingCash": 9000, "stallRent": 1 },
                "actors": [ { "kind": "HUMAN", "role": "FARMER" } ] }""",
        )
        val overrides = scenario.overrides + parse("--set", "stallRent=5").overrides
        val run = runWorld(scenario, overrides = overrides).single()
        assertEquals(9_000, run.world.state.tunables.farmerStartingCash)
        assertEquals(5, run.world.state.tunables.stallRent)
        assertEquals(
            9_000,
            World.start(scenario.actors, 1, Balance.DEFAULT.withOverrides(overrides)).players.single().cash,
        )
        assertTrue(worldReport(listOf(run)).startsWith("Overrides: {\"farmerStartingCash\":9000,\"stallRent\":5}\n"))
    }

    @Test
    fun anUnknownNameOrAWrongTypeFailsWithTheValidNames() {
        val unknown = assertFailsWith<ScenarioException> { parse("--set", "npcFillPercent=85") }.message.orEmpty()
        assertTrue("npcFillPercent" in unknown && "npcFloorPercent" in unknown && "stallRent" in unknown, unknown)

        val wrongType = assertFailsWith<ScenarioException> { parse("--set", "stallRent=cheap") }.message.orEmpty()
        assertTrue("stallRent" in wrongType && "cheap" in wrongType && "Long" in wrongType, wrongType)

        val sweptMap = assertFailsWith<ScenarioException> { parse("--sweep", "villageDemand=1..3:1") }.message.orEmpty()
        assertTrue("villageDemand" in sweptMap, sweptMap)

        assertFailsWith<ScenarioException> { parse("--sweep", "stallRent=100..50:10") }
        assertFailsWith<ScenarioException> { parse("--sweep", "stallRent=1..2") }
        assertFailsWith<ScenarioException> { parse("--set", "=3") }
        assertFailsWith<ScenarioException> { parse("--overrides", "no-such-file.json") }
    }

    @Test
    fun overridesSurviveASaveAndAWorldPlaysThem() {
        val tunables = Balance.DEFAULT.withOverrides(mapOf("stallRent" to JsonPrimitive(300)))
        val start = GameState.newVendor(seed = 1, tunables)
        val bot = VendorBrain(Table(start), "p1")
        bot.play(3)
        assertEquals(300, bot.state.lastNight!!.players.single().rent)
        assertEquals(tunables, roundTrip(bot.state).tunables)
    }

    @Test
    fun aSweepOverThreeValuesWritesThreeRows() {
        val command = parse("solo", "--sweep", "displayAllowance=10..30:10")
        val sweep = command.sweep!!
        assertEquals(listOf(10L, 20L, 30L), sweep.values)
        val result = runSweep(Scenarios.named("solo"), sweep, seeds = 1, years = 1)
        val dir = Files.createTempDirectory("sweep").toFile()
        val files = writeSweep(result, emptyMap(), dir)

        val lines = File(dir, "sweep.csv").readLines()
        assertEquals(listOf("# overrides: {}", "# sweep: displayAllowance=10..30:10"), lines.take(2))
        assertEquals("displayAllowance,money_supply,flow_town_buyers", lines[2].substringBefore(",flow_wholesale"))
        assertEquals(listOf("10", "20", "30"), lines.drop(3).map { it.substringBefore(',') })
        assertEquals(3, lines.size - 3)
        val parsed = CsvTable.parse(File(dir, "sweep.csv").readText())
        assertEquals(result.table.header, parsed.header)
        assertEquals(result.table.rows, parsed.rows)
        CheckBooks.load().checks.forEach { check ->
            assertTrue(parsed.column("check_" + check.id).all { it in Verdict.entries.map { v -> v.label } }, check.id)
        }

        // Each value's own CSVs, starting with the overrides that value ran with.
        val sixty = File(dir, "displayAllowance=30/actors.csv")
        assertTrue(sixty in files, "$files")
        assertEquals("# overrides: {\"displayAllowance\":30}", sixty.readLines().first())

        // The swept value reaches the world: a bigger display allowance, more stall sales for the players.
        val townBuyers = result.table.column("flow_town_buyers").map { it.toLong() }
        assertTrue(townBuyers[0] < townBuyers[2], "$townBuyers")
        assertEquals(30, result.runs.getValue(30).single().world.state.tunables.displayAllowance)
        assertEquals(CHIEF_OFF, result.runs.getValue(20).single().world.state.tunables)
    }

    @Test
    fun aSweepRowSumsUpTheRunsCsvs() {
        val result = runSweep(Scenarios.named("solo"), Sweep("stallRent", 100, 100, 1), seeds = 2, years = 1)
        val runs = result.runs.getValue(100)
        val row = result.table.records().single()
        val supply = runs.map { run -> run.world.state.players.sumOf { it.cash + it.savings + it.boardCash } }.average()
        assertEquals(Math.round(supply).toString(), row["money_supply"])
        val townBuyers = runs.map { run -> run.recorder.town.column("flow_town_buyers").sumOf { it.toLong() } }
        assertEquals(Math.round(townBuyers.average()).toString(), row["flow_town_buyers"])
        val farmerIncome = runs.map { run -> run.recorder.actorRows("p1").sumOf { it.getValue("income").toLong() } }
        assertEquals(Math.round(farmerIncome.average()).toString(), row["p1_income"])
        assertEquals(1 + 1 + MoneyFlow.entries.size + 5 * 4 + 2 * CheckBooks.load().checks.size, row.size)
    }

    private fun roundTrip(state: GameState): GameState {
        val save = SaveCodec.encode(state)
        assertTrue("tunables" in Json.parseToJsonElement(save).jsonObject.getValue("state").jsonObject)
        return (SaveCodec.decode(save) as DecodeResult.Ok).state
    }

    private companion object {
        /** The defaults as a world runner's world plays them: the AI Chief off (CTL-932), incidents Off, politics Clean (CTL-956). */
        val CHIEF_OFF = Balance.DEFAULT.copy(
            // CTL-1024: growing pains off too.
            government = Balance.DEFAULT.government.copy(
                aiChiefBuilds = false,
                town = Balance.DEFAULT.government.town.copy(
                    pains = Balance.DEFAULT.government.town.pains.copy(enabled = false),
                    // CTL-1030: building upkeep off too.
                    upkeep = Balance.DEFAULT.government.town.upkeep.copy(enabled = false),
                ),
            ),
            drama = Balance.DEFAULT.drama.copy(incidents = IncidentLevel.OFF, politics = Politics.CLEAN),
            requests = Balance.DEFAULT.requests.copy(haulChancePercent = 0),
        )
    }
}
