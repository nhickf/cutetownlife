package com.creativegrpcx.cutetownlife.tools.simbots

import com.creativegrpcx.cutetownlife.core.ai.VendorBrain
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.FlowClass
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.MoneyFlow
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.level
import com.creativegrpcx.cutetownlife.core.sim.reduce
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonPrimitive

/** What the checks measure: active time, milestones, the money supply, and the gate's median. */
class MeasuresTest {
    @Test
    fun theVendorWaitsInsteadOfWalkingAndEarnsTheSame() {
        // A wide display, so the vendor has room for a 15:00 reserve and waits for it (Design Review B2's room is
        // otherwise mostly used by the morning listing).
        val wide = mapOf("displayAllowance" to 200, "stallCap" to 200).mapValues { JsonPrimitive(it.value) }
        // The AI Chief off, as the world runner below plays it (CTL-932): its projects would grow the village.
        val tunables = Balance.DEFAULT.withOverrides(wide).let {
            it.copy(government = it.government.copy(aiChiefBuilds = false))
        }
        val vendor = VendorBrain(seed = 1, start = GameState.newVendor(seed = 1, tunables)).apply {
            play(GameDate.DAYS_PER_YEAR)
        }
        val waits = vendor.log.filter { it.action is Action.Wait }
        assertTrue(waits.size > 20, "${waits.size} waits")

        // The same days played with Walk in place of Wait: the same money, more active time.
        var walked = GameState.newVendor(seed = 1, tunables)
        var walkedMinutes = 0
        vendor.log.forEach { logged ->
            val action = (logged.action as? Action.Wait)?.let { Action.Walk(it.minutes) } ?: logged.action
            val outcome = reduce(walked, action)
            assertEquals(null, outcome.rejection, "$logged")
            if (outcome.state.date !=
                walked.date
            ) {
                walkedMinutes += outcome.state.lastNight!!.players.single().activeMinutes
            }
            walked = outcome.state
        }
        assertEquals(vendor.state.players.single().cash, walked.players.single().cash)
        assertEquals(vendor.state.players.single().lastSeasonFlows, walked.players.single().lastSeasonFlows)
        val waitedMinutes = waits.sumOf { (it.action as Action.Wait).minutes }
        val activeMinutes = runWorld(Scenario("vendor", 1, 1, listOf(ActorSpec(Kind.HUMAN, Role.VENDOR)), wide))
            .single().recorder.days.column("active_minutes").sumOf { it.toInt() }
        assertEquals(walkedMinutes - waitedMinutes, activeMinutes)
    }

    @Test
    fun milestonesLogEverySkillLevelAndNoPurchase() {
        val run = runWorld(Scenarios.named("solo"), seeds = 1, years = 1).single()
        val logged = run.recorder.milestones.records()
        run.world.seats.forEach { actor ->
            val player = run.world.state.players.first { it.id == actor.playerId }
            Skill.entries.forEach { skill ->
                val levels = logged.filter {
                    it["actor"] == actor.playerId && it["kind"] == Recorder.KIND_SKILL_LEVEL &&
                        it.getValue("what").startsWith(skill.name.lowercase() + " ")
                }.map { it.getValue("what").substringAfterLast(' ').toInt() }
                assertEquals((2..player.level(skill)).toList(), levels, "${actor.playerId} $skill")
            }
        }
        assertTrue(logged.any { it["kind"] == Recorder.KIND_UNLOCK && it["what"] == "crop carrot" }, "$logged")
        // Purchases are milestones too (CTL-311), and the brains buy since CTL-312: each UPGRADE row is one bought.
        val kinds = setOf(Recorder.KIND_SKILL_LEVEL, Recorder.KIND_UNLOCK, Recorder.KIND_UPGRADE)
        assertTrue(kinds.containsAll(logged.map { it["kind"] }.toSet()), "$logged")
        val upgrades = logged.count { it["kind"] == Recorder.KIND_UPGRADE }
        assertEquals(
            upgrades,
            run.recorder.actors.records().groupBy {
                it["actor"]
            }.values.sumOf { it.last().getValue("upgrades_bought").toInt() },
        )
        // Each season's count in actors.csv adds up to the log.
        assertEquals(logged.size, run.recorder.actors.column("milestones").sumOf { it.toInt() })

        // A butcher's first day is purchases (chicks, feed, a piglet; the permit comes with the role since CTL-402)
        // and a feeding: only the feeding's level and its unlock are logged, nothing for what it bought.
        val butcher = runWorld(Scenario("barn", 1, 1, listOf(ActorSpec(Kind.HUMAN, Role.BUTCHER))), years = 1).single()
        val firstDay = butcher.world.seats.single().bot.log.filter { it.date == GameDate.FIRST }.map { it.action }
        assertTrue(firstDay.none { it is Action.BuyPermit } && firstDay.any { it is Action.BuyAnimal }, "$firstDay")
        val dayOne = butcher.recorder.milestones.records().filter { it["day"] == "1" }.map { it.getValue("what") }
        assertEquals(listOf("livestock 2", "animal piglet"), dayOne)
    }

    @Test
    fun faucetsLessSinksAreTheChangeInTheMoneySupply() {
        listOf("solo", "server-8", "one-role").forEach { name ->
            val scenario = Scenarios.named(name)
            val run = runWorld(scenario, seeds = 1, years = 2).single()
            val start = World.start(scenario.actors, 1)
            var supply = start.players.sumOf { it.cash + it.savings }
            var debt = start.players.sumOf { it.debt }
            run.recorder.town.records().forEach { season ->
                val next = season.getValue("money_supply").toLong()
                val nextDebt = season.getValue("debt").toLong()
                val net = season.getValue("faucets").toLong() - season.getValue("sinks").toLong() +
                    season.getValue("transfers").toLong()
                // Rent or a loan payment cash can't cover is charged as a sink but becomes debt, not less cash.
                assertEquals(next - supply, net + (nextDebt - debt), "$name ${season["year"]} ${season["season"]}")
                if (nextDebt == debt) assertEquals(next - supply, net)
                supply = next
                debt = nextDebt
            }
        }
        // Without debt (only farmers), faucets − sinks is exactly the change.
        val farmers = runWorld(Scenarios.named("one-role"), seeds = 1, years = 1).single()
        assertTrue(farmers.recorder.town.column("debt").all { it == "0" })
        val flows = farmers.recorder.town.records().first()
        assertEquals(
            flows.getValue("faucets").toLong(),
            MoneyFlow.entries.filter { it.flowClass == FlowClass.FAUCET }
                .sumOf { flows.getValue("flow_" + it.name.lowercase()).toLong() },
        )
    }

    @Test
    fun theGateUsesTheMedianOfTheSeeds() {
        val runs = runAll { listOf(VendorBrain(it)) }
        val result = gate(runs, mapOf("Vendor" to Target(0L..1L, 0L..1L))).single()
        assertEquals(median(runs.map { it.week1Average.toDouble() })!!.toLong(), result.week1)
        assertEquals(median(runs.map { it.lastWeekAverage.toDouble() })!!.toLong(), result.lastWeek)
    }
}
