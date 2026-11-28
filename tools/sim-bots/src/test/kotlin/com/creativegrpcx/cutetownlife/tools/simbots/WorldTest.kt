package com.creativegrpcx.cutetownlife.tools.simbots

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.SaveCodec
import java.security.MessageDigest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class WorldTest {
    private val farmer = ActorSpec(Kind.HUMAN, Role.FARMER)
    private val vendor = ActorSpec(Kind.HUMAN, Role.VENDOR)

    @Test
    fun eachActorActsAsItsOwnPlayerAndTheNightRunsOnceADay() {
        val world = World(listOf(farmer, farmer, vendor), seed = 1).apply { play(10) }

        assertEquals(listOf("p1", "p2", "p3"), world.state.players.map { it.id })
        world.seats.forEach { actor ->
            assertTrue(actor.bot.log.isNotEmpty(), actor.playerId)
            assertTrue(actor.bot.log.all { it.playerId == actor.playerId }, actor.playerId)
            assertEquals(10, actor.bot.log.count { it.action == Action.Sleep }, actor.playerId)
            assertEquals(emptyList(), actor.bot.rejections, actor.playerId)
        }
        assertEquals(GameDate(11), world.state.date)
        // One night a day, started by the day's last actor going to bed.
        assertEquals(10, world.nightTriggers.size)
        world.nightTriggers.forEachIndexed { day, trigger ->
            assertEquals(world.order(day).last().playerId, trigger.playerId)
            assertEquals(Action.Sleep, trigger.action)
        }
    }

    @Test
    fun theFirstActorRotatesByOneEachDay() {
        val world = World(listOf(farmer, farmer, vendor), seed = 1)
        assertEquals(listOf("p1", "p2", "p3"), world.order(0).map { it.playerId })
        assertEquals(listOf("p2", "p3", "p1"), world.order(1).map { it.playerId })
        assertEquals(listOf("p3", "p1", "p2"), world.order(2).map { it.playerId })
        assertEquals(listOf("p1", "p2", "p3"), world.order(3).map { it.playerId })

        // Played in that order, the last to bed (who starts the night) rotates too.
        world.play(3)
        assertEquals(listOf("p3", "p1", "p2"), world.nightTriggers.map { it.playerId })
    }

    @Test
    fun theSameScenarioAndSeedGiveTheSameWorld() {
        val solo = Scenarios.named("solo")
        fun endOfYear1() = World(solo.actors, seed = 1).apply { play(GameDate.DAYS_PER_YEAR) }.state
        val save = SaveCodec.encode(endOfYear1())
        assertEquals(save, SaveCodec.encode(endOfYear1()))
        // Pinned: solo, seed 1, after day 112's night. An engine or brain change that moves this must say so.
        assertEquals(SOLO_SEED_1_DAY_112, sha256(save))
    }

    @Test
    fun theScenarioFilesLoad() {
        val names = Scenarios.all().map { it.name }
        assertTrue(names.containsAll(listOf("solo", "server-4", "server-8")), "$names")
        assertEquals(5, Scenarios.named("solo").actors.size)
        assertEquals(4, Scenarios.named("solo").actors.count { it.kind == Kind.NEIGHBOR })
        assertEquals(8, Scenarios.named("server-8").actors.count { it.kind == Kind.HUMAN })
    }

    @Test
    fun anUnknownRoleFailsNamingTheFileAndTheField() {
        val error = assertFailsWith<ScenarioException> {
            Scenarios.parse("bad.json", scenario(actor = """{ "kind": "HUMAN", "role": "CHEF" }"""))
        }
        val message = error.message.orEmpty()
        assertTrue("bad.json" in message && "CHEF" in message && "role" in message, message)
    }

    @Test
    fun anUnknownFieldFailsNamingTheFileAndTheField() {
        val error = assertFailsWith<ScenarioException> {
            Scenarios.parse("bad.json", scenario(extra = """"weather": "sunny","""))
        }
        val message = error.message.orEmpty()
        assertTrue("bad.json" in message && "weather" in message, message)
    }

    @Test
    fun anUnknownOverrideFailsWithTheValidNames() {
        val error = assertFailsWith<ScenarioException> {
            Scenarios.parse("bad.json", scenario(extra = """"overrides": { "npcFillPercent": 85 },"""))
        }
        val message = error.message.orEmpty()
        assertTrue("bad.json" in message && "overrides" in message && "npcFillPercent" in message, message)
        assertTrue("npcVendorSharePercent" in message, message)
    }

    @Test
    fun theWorldCommandReadsScenariosSeedsAndYears() {
        assertEquals(WorldCommand(emptyList(), null, null), WorldCommand.parse(listOf("world")))
        assertEquals(
            WorldCommand(listOf("solo"), seeds = 1, years = 1),
            WorldCommand.parse("world solo --seeds 1 --years 1".split(" ")),
        )
        assertFailsWith<ScenarioException> { WorldCommand.parse("world --seeds none".split(" ")) }
        assertFailsWith<ScenarioException> { WorldCommand.parse("world --fast".split(" ")) }
    }

    @Test
    fun aQuickRunReportsEveryActor() {
        val runs = runWorld(Scenarios.named("server-4"), seeds = 1, years = 1)
        val text = worldReport(runs)
        assertTrue("World: server-4, 112 days x 1 seeds" in text, text)
        assertTrue("112 nights" in text, text)
        (1..5).forEach { assertTrue(Regex("""p$it\s+(HUMAN|NEIGHBOR)\s""").containsMatchIn(text), text) }
    }

    private fun scenario(actor: String = """{ "kind": "HUMAN", "role": "FARMER" }""", extra: String = "") =
        """{ "name": "bad", "years": 1, "seeds": 1, $extra "actors": [ $actor ] }"""

    private fun sha256(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

    private companion object {
        const val SOLO_SEED_1_DAY_112 = "ef02bee6c43a2cd15e9a1afb0a92ebf66b93c3ae87dd5e94afe15da4c62f9f33"
    }
}
