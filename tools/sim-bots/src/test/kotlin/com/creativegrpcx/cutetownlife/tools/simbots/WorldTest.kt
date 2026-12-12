package com.creativegrpcx.cutetownlife.tools.simbots

import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Villagers
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.CRAFTED_JEWELRY
import com.creativegrpcx.cutetownlife.core.sim.CookingTunables
import com.creativegrpcx.cutetownlife.core.sim.EconomyEventKind
import com.creativegrpcx.cutetownlife.core.sim.Family
import com.creativegrpcx.cutetownlife.core.sim.FundLine
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.GovernmentTunables
import com.creativegrpcx.cutetownlife.core.sim.IncidentLevel
import com.creativegrpcx.cutetownlife.core.sim.MoneyFlow
import com.creativegrpcx.cutetownlife.core.sim.Politics
import com.creativegrpcx.cutetownlife.core.sim.RequestKind
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.SaveCodec
import com.creativegrpcx.cutetownlife.core.sim.TownProject
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import java.security.MessageDigest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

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
    fun worldsPlayIncidentsOffAndPoliticsCleanUnlessTheScenarioSetsThem() {
        // CTL-956: brains never answer incidents, so a world turns them off unless its overrides set them.
        val plain = World(listOf(farmer), seed = 1)
        assertEquals(IncidentLevel.OFF, plain.state.tunables.drama.incidents)
        assertEquals(Politics.CLEAN, plain.state.tunables.drama.politics)
        assertEquals(IncidentLevel.OFF, BOT_TUNABLES.drama.incidents)
        assertEquals(Politics.CLEAN, BOT_TUNABLES.drama.politics)

        assertEquals(DramaKept(), World.dramaIn(emptyMap()))
        assertEquals(DramaKept(), World.dramaIn(mapOf("government.aiChiefBuilds" to JsonPrimitive(true))))
        assertEquals(DramaKept(incidents = true), World.dramaIn(mapOf("drama.incidents" to JsonPrimitive("LOW"))))
        assertEquals(DramaKept(politics = true), World.dramaIn(mapOf("drama.politics" to JsonPrimitive("DRAMA"))))
        assertEquals(DramaKept(true, true), World.dramaIn(mapOf("drama" to JsonObject(emptyMap()))))

        val scenario = Scenarios.named("solo-incidents")
        val tunables = Balance.DEFAULT.withOverrides(scenario.overrides)
        val world = World(scenario.actors, seed = 1, tunables, drama = World.dramaIn(scenario.overrides))
        assertEquals(IncidentLevel.NORMAL, world.state.tunables.drama.incidents)
        assertEquals(Politics.CLEAN, world.state.tunables.drama.politics)
    }

    @Test
    fun theIncidentsScenarioCountsTheHumansTheftsAndColds() {
        val scenario = Scenarios.named("solo-incidents")
        val run = runWorld(scenario, seeds = 1, years = 1).single()
        val counts = run.world.incidents
        // Only the human (p1, the farmer) has incidents; a year of nights past the quiet week brings some.
        assertTrue(counts.keys.all { it == "p1" }, counts.toString())
        val human = counts.getValue("p1")
        assertTrue(human.thefts + human.sickDays > 0, human.toString())
        assertTrue(human.units >= human.thefts, human.toString())
        assertTrue(worldReport(listOf(run)).contains("Incidents (report only)"))
        assertTrue(World(listOf(farmer), seed = 1).apply { play(20) }.incidents.isEmpty())
    }

    @Test
    fun theQuarryRoadOpensOnTheScenariosDay() {
        val world = World(listOf(farmer), seed = 1, quarryOpensDay = 3)
        world.play(1)
        assertTrue(TownProject.QUARRY_ROAD !in world.state.projects)
        world.play(2)
        assertTrue(TownProject.QUARRY_ROAD in world.state.projects)
        assertTrue(TownProject.QUARRY_ROAD !in World(listOf(farmer), seed = 1).apply { play(3) }.state.projects)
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
    fun townProjectsLeaveTheBrainsPlayAsItWas() {
        // CTL-932: a world runner's world has the AI Chief off (no scenario override), no brain donates, and the
        // Village Fund takes in the same pesos in the night's new TOWN_PROJECT step as it did in the morning; the save
        // differs only by the `government` tunables, the empty `townProject`, the night's `projectFinished` (null) and
        // version 42: without them it is byte for byte CTL-930's (BEFORE_CTL_932).
        val solo = Scenarios.named("solo")
        val state = World(solo.actors, seed = 1).apply { play(GameDate.DAYS_PER_YEAR) }.state
        assertEquals(false, state.tunables.government.aiChiefBuilds)
        assertEquals(null, state.townProject)
        assertTrue(state.players.none { (it.flowsSeason[MoneyFlow.DONATION] ?: 0L) != 0L })
        val root = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        assertEquals(BEFORE_CTL_932, sha256(withoutTownProjects(root).toString()))
    }

    @Test
    fun theFundBookLeavesTheBrainsPlayAsItWas() {
        // CTL-934: the Fund book only writes down what the Village Fund already did; the fund moves by the same pesos
        // in the same steps, so the save differs only by `fundBook` and version 43: without them it is byte for byte
        // CTL-932's (BEFORE_CTL_934). The book agrees with the fund to the peso.
        val solo = Scenarios.named("solo")
        val state = World(solo.actors, seed = 1).apply { play(GameDate.DAYS_PER_YEAR) }.state
        assertEquals(state.villageFund, state.fundBook.thisSeason.closing)
        val root = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        assertEquals(BEFORE_CTL_934, sha256(withoutFundBook(root).toString()))
    }

    @Test
    fun theReporterLeavesTheBrainsPlayAsItWas() {
        // CTL-941: no brain reports, so nobody holds a lead and no story runs; the save differs only by `stories`, each
        // player's `reporter` (null) and `harvestMark`, the `news` tunables and version 46: without them it is byte for
        // byte CTL-938's (BEFORE_CTL_941).
        val solo = Scenarios.named("solo")
        val state = World(solo.actors, seed = 1).apply { play(GameDate.DAYS_PER_YEAR) }.state
        assertTrue(state.players.all { it.reporter == null })
        assertTrue(state.stories.isEmpty())
        val root = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        assertEquals(BEFORE_CTL_941, sha256(withoutNews(root).toString()))
    }

    @Test
    fun theBookLeavesTheBrainsPlayAsItWas() {
        // CTL-944: the book records every player's harvests, catches, finds and dishes, but no brain reads it, and in
        // the solo year no actor completes a set, so no bonus applies; the save differs only by each player's `book`
        // and `setsComplete`, the `collection` tunables and version 47: without them it is byte for byte CTL-941's
        // (BEFORE_CTL_944).
        val solo = Scenarios.named("solo")
        val state = World(solo.actors, seed = 1).apply { play(GameDate.DAYS_PER_YEAR) }.state
        assertTrue(state.players.any { it.book.isNotEmpty() })
        assertTrue(state.players.all { it.setsComplete.isEmpty() })
        val root = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        assertEquals(BEFORE_CTL_944, sha256(withoutBook(root).toString()))
    }

    @Test
    fun theFiestaBudgetTreasurerAndRecallLeaveTheBrainsPlayAsItWas() {
        // CTL-947: no brain proposes, asks or votes, so the fiesta budget stays ₱0 (nothing is paid, no demand points),
        // Carmen stays Treasurer (no salary) and no recall opens; the save differs only by `fiestaBudget`, `fiestaSpent`,
        // `recall`, `recallAskers`, `lastElection`, the offices' `treasurer`, each Fund book entry's `approvedBy`, the
        // night's `recall` and `fiestaPaid`, the government's new numbers and version 48: without them it is byte for
        // byte CTL-944's (BEFORE_CTL_947).
        val solo = Scenarios.named("solo")
        val state = World(solo.actors, seed = 1).apply { play(GameDate.DAYS_PER_YEAR) }.state
        assertEquals(0L, state.fiestaBudget)
        assertEquals(null, state.fiestaSpent)
        assertEquals(null, state.recall)
        assertTrue(state.fundBook.entries.none { it.line == FundLine.FIESTA || it.line == FundLine.SALARIES })
        val root = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        assertEquals(BEFORE_CTL_947, sha256(withoutFiesta(root).toString()))
    }

    @Test
    fun thePhotoContestLeavesTheBrainsPlayAsItWas() {
        // CTL-951: no brain enters a photo contest or sends a photo to the Daily; the save differs only by
        // `photoEntries`, `hallPhoto`, `dailyEntries` and `readerPhoto`, the night's `photoContest` and `readerPhoto`, the
        // new photo tunables and version 51: without them it is byte for byte CTL-950's (BEFORE_CTL_951).
        val solo = Scenarios.named("solo")
        val state = World(solo.actors, seed = 1).apply { play(GameDate.DAYS_PER_YEAR) }.state
        assertTrue(state.photoEntries.isEmpty() && state.dailyEntries.isEmpty())
        assertEquals(null, state.hallPhoto)
        assertEquals(null, state.readerPhoto)
        val root = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        assertEquals(BEFORE_CTL_951, sha256(withoutPhotoContest(root).toString()))
    }

    @Test
    fun incidentsOffLeaveTheBrainsPlayAsItWas() {
        // CTL-956: a world plays incidents Off and politics Clean, and no brain buys the door lock or treats a cold; the
        // save differs only by each player's `doorLock` and `sick`, the night's players' `theft` and `sick`, the `drama`
        // tunables and version 52: without them it is byte for byte CTL-951's (BEFORE_CTL_956).
        val solo = Scenarios.named("solo")
        val state = World(solo.actors, seed = 1).apply { play(GameDate.DAYS_PER_YEAR) }.state
        assertTrue(state.players.all { !it.doorLock && it.sick == null })
        val root = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        assertEquals(BEFORE_CTL_956, sha256(withoutDrama(root).toString()))
    }

    @Test
    fun lostThingsLeaveTheBrainsPlayAsItWas() {
        // CTL-957: worlds play incidents Off, so no FIND is posted and no brain finishes one; the save differs only by
        // the drama tunables' new numbers and version 53: without them it is byte for byte CTL-956's (BEFORE_CTL_957).
        val solo = Scenarios.named("solo")
        val state = World(solo.actors, seed = 1).apply { play(GameDate.DAYS_PER_YEAR) }.state
        assertTrue(state.requests.none { it.kind == RequestKind.FIND })
        val root = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        assertEquals(BEFORE_CTL_957, sha256(withoutLostThings(root).toString()))
    }

    @Test
    fun scandalsLeaveTheBrainsPlayAsItWas() {
        // CTL-958: worlds play politics Clean, so no AI Chief skims and no brain skims or reports; the save differs only
        // by the empty `scandals`, each player's `scandalUntil`, the offices' `caught`, each Fund book entry's `receipt`,
        // the night's `hearing`, the drama tunables' scandal numbers and version 54: without them it is byte for byte
        // CTL-957's (BEFORE_CTL_958).
        val solo = Scenarios.named("solo")
        val state = World(solo.actors, seed = 1).apply { play(GameDate.DAYS_PER_YEAR) }.state
        assertTrue(state.scandals.isEmpty())
        assertTrue(state.fundBook.entries.all { it.receipt })
        val root = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        assertEquals(BEFORE_CTL_958, sha256(withoutScandals(root).toString()))
    }

    @Test
    fun theDeepCaveLeavesTheBrainsPlayAsItWas() {
        // CTL-962: the miner brain goes no deeper than brainMaxFloor (20), so it plays floors 1–20 as before; the save
        // differs only by the mining tunables (floors 40, the bands from 21 and 31, the junkshop's new goods, gold ore's
        // smelt, wholeFinds, brainMaxFloor) and version 55: without them it is byte for byte CTL-958's
        // (BEFORE_CTL_962, the solo pin before this ticket).
        val solo = Scenarios.named("solo")
        val state = World(solo.actors, seed = 1).apply { play(GameDate.DAYS_PER_YEAR) }.state
        assertEquals(20, state.tunables.mining.brainMaxFloor)
        assertTrue(state.players.all { it.mining.elevator <= 20 })
        val root = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        assertEquals(BEFORE_CTL_962, sha256(withoutDeepCave(root).toString()))
    }

    @Test
    fun fireLeavesTheBrainsPlayAsItWas() {
        // CTL-965: worlds play incidents Off and no brain cooks, buys the extinguisher or repairs a kitchen; the save
        // differs only by each player's `extinguisher`, `scorched` and `cookedOn`, the night's players' `fire`, the
        // drama tunables' fire numbers and version 56: without them it is byte for byte CTL-962's (BEFORE_CTL_965).
        val solo = Scenarios.named("solo")
        val state = World(solo.actors, seed = 1).apply { play(GameDate.DAYS_PER_YEAR) }.state
        assertTrue(state.players.all { !it.extinguisher && it.scorched == null && it.cookedOn == null })
        val root = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        assertEquals(BEFORE_CTL_965, sha256(withoutFire(root).toString()))
    }

    @Test
    fun postsLeaveTheBrainsPlayAsItWas() {
        // CTL-967: no brain applies for a post or works its shift; the save differs only by each player's `post`,
        // `postShifts` and `postPayDue`, the state's `onDuty`, the government's post numbers, the night's `postPay`,
        // `watchOnDuty` and `healthDeskOpen`, and version 57: without them it is byte for byte CTL-965's (BEFORE_CTL_967).
        val solo = Scenarios.named("solo")
        val state = World(solo.actors, seed = 1).apply { play(GameDate.DAYS_PER_YEAR) }.state
        assertTrue(state.players.all { it.post == null && it.postShifts == 0 && it.postPayDue == 0L })
        assertTrue(state.onDuty.isEmpty())
        val root = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        assertEquals(BEFORE_CTL_967, sha256(withoutPosts(root).toString()))
    }

    @Test
    fun craftingLeavesTheBrainsPlayAsItWas() {
        // CTL-969: no brain crafts jewelry or rents a festival stall; the save differs only by the relationships'
        // `crafted` recipes, the festival stalls' `craftedPool` and `craftedFiestaPool`, and version 58: without them it
        // is byte for byte CTL-967's (BEFORE_CTL_969).
        val solo = Scenarios.named("solo")
        val state = World(solo.actors, seed = 1).apply { play(GameDate.DAYS_PER_YEAR) }.state
        assertTrue(state.players.none { p -> CRAFTED_JEWELRY.any { p.inventory.count(it) > 0 } })
        val root = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        assertEquals(BEFORE_CTL_969, sha256(withoutCrafting(root).toString()))
    }

    @Test
    fun theYoungAdultsChoiceLeavesTheBrainsPlayAsItWas() {
        // CTL-971: no brain has children, so none chooses a future, moves out or writes; the save differs only by the
        // family tunables' `ownLifeReputation` and `letterPesos` and version 59: without them it is byte for byte
        // CTL-969's (BEFORE_CTL_971).
        val solo = Scenarios.named("solo")
        val state = World(solo.actors, seed = 1).apply { play(GameDate.DAYS_PER_YEAR) }.state
        assertTrue(state.players.all { it.family.children.isEmpty() })
        val root = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        assertEquals(BEFORE_CTL_971, sha256(withoutYoungAdults(root).toString()))
    }

    @Test
    fun theNextGenerationLeavesTheBrainsPlayAsItWas() {
        // CTL-973: no brain has children, so none retires; the save differs only by each player's `generation` and
        // `elders`, the family's `lastChildNumber`, the family tunables' three retire numbers and version 60: without
        // them it is byte for byte CTL-971's (BEFORE_CTL_973).
        val solo = Scenarios.named("solo")
        val state = World(solo.actors, seed = 1).apply { play(GameDate.DAYS_PER_YEAR) }.state
        assertTrue(state.players.all { it.generation == 1 && it.elders == null })
        val root = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        assertEquals(BEFORE_CTL_973, sha256(withoutNextGeneration(root).toString()))
    }

    @Test
    fun joiningLeavesTheBrainsPlayAsItWas() {
        // CTL-978: no brain joins, hosts or bans; the save differs only by each player's `deviceId`, `look` and
        // `pronoun`, the world's `hostDeviceId`, `banned` and `maxPlayers` and version 61: without them it is byte for
        // byte CTL-973's (BEFORE_CTL_978).
        val solo = Scenarios.named("solo")
        val state = World(solo.actors, seed = 1).apply { play(GameDate.DAYS_PER_YEAR) }.state
        assertTrue(state.players.all { it.deviceId == null } && state.hostDeviceId == null && state.banned.isEmpty())
        val root = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        assertEquals(BEFORE_CTL_978, sha256(withoutJoining(root).toString()))
    }

    @Test
    fun awayPlayersLeaveTheBrainsPlayAsItWas() {
        // CTL-979: no brain goes away or times out, and the night still runs when the last player goes to bed; the save
        // differs only by each player's `away` and version 62: without them it is byte for byte CTL-978's
        // (BEFORE_CTL_979).
        val solo = Scenarios.named("solo")
        val state = World(solo.actors, seed = 1).apply { play(GameDate.DAYS_PER_YEAR) }.state
        assertTrue(state.players.all { it.away == null })
        val root = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        assertEquals(BEFORE_CTL_979, sha256(withoutAway(root).toString()))
    }

    @Test
    fun helpersLeaveTheBrainsPlayAsItWas() {
        // CTL-980: no brain hires helpers or goes away, so no helper night runs; the save differs only by each player's
        // helpers, lastListed and awayNights, each night summary's helpers, the helper tunables and version 63: without
        // them it is byte for byte CTL-979's (BEFORE_CTL_980).
        val solo = Scenarios.named("solo")
        val state = World(solo.actors, seed = 1).apply { play(GameDate.DAYS_PER_YEAR) }.state
        assertTrue(state.players.all { it.helpers == null && it.awayNights.isEmpty() })
        val root = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        assertEquals(BEFORE_CTL_980, sha256(withoutHelpers(root).toString()))
    }

    @Test
    fun boardTradesLeaveTheBrainsPlayAsItWas() {
        // CTL-989: the board's fills are logged as BoardTrades (each player's boardTradesToday, each night summary's
        // boardTrades); nothing reads them in the engine, so the play is unchanged: without them and version 64 the save
        // is byte for byte CTL-980's (BEFORE_CTL_989).
        val solo = Scenarios.named("solo")
        val state = World(solo.actors, seed = 1).apply { play(GameDate.DAYS_PER_YEAR) }.state
        val root = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        assertEquals(BEFORE_CTL_989, sha256(withoutBoardTrades(root).toString()))
    }

    @Test
    fun ranksLeaveTheBrainsPlayAsItWas() {
        // CTL-994: ranks are read by no brain; the save differs only by each player's rank, each night summary's
        // rankUp, the RANK_UP notices in the actors' inboxes (sim-bots' actors are humans), the town tunables and
        // version 65: without them it is byte for byte CTL-989's (BEFORE_CTL_994).
        val solo = Scenarios.named("solo")
        val state = World(solo.actors, seed = 1).apply { play(GameDate.DAYS_PER_YEAR) }.state
        val root = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        assertEquals(BEFORE_CTL_994, sha256(withoutRanks(root).toString()))
    }

    @Test
    fun townLevelsLeaveTheBrainsPlayAsItWas() {
        // CTL-995: no brain reads the town level, the growth pace or the town jobs, and NORMAL multiplies growth by
        // 100; the save differs only by the world's level, its day and the pace, each night summary's townLevelUp, the
        // town tunables' new numbers, each project's legacy flag and version 66: without them it is byte for byte
        // CTL-994's (BEFORE_CTL_995).
        val solo = Scenarios.named("solo")
        val state = World(solo.actors, seed = 1).apply { play(GameDate.DAYS_PER_YEAR) }.state
        val root = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        assertEquals(BEFORE_CTL_995, sha256(withoutTownLevels(root).toString()))
    }

    @Test
    fun legacyProjectsLeaveTheBrainsPlayAsItWas() {
        // CTL-997: no brain reads the legacy projects, none opens before Town (no sim world reaches one), and with none
        // built the demand is unchanged; the save differs only by the legacy rows in the projects and their order, the
        // town tunables' legacy numbers, legacyDonors and version 67: without them it is byte for byte CTL-995's
        // (BEFORE_CTL_997).
        val solo = Scenarios.named("solo")
        val state = World(solo.actors, seed = 1).apply { play(GameDate.DAYS_PER_YEAR) }.state
        val root = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        assertEquals(BEFORE_CTL_997, sha256(withoutLegacy(root).toString()))
    }

    @Test
    fun theRegionalFairLeavesTheBrainsPlayAsItWas() {
        // CTL-998: no brain enters the fair and no sim world reaches Town in its first year, so no fair is held and the
        // demand is unchanged; the save differs only by fairEntries, fairWonOn, the town tunables' fair numbers and
        // version 68: without them it is byte for byte CTL-997's (BEFORE_CTL_998).
        val solo = Scenarios.named("solo")
        val state = World(solo.actors, seed = 1).apply { play(GameDate.DAYS_PER_YEAR) }.state
        val root = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        assertEquals(BEFORE_CTL_998, sha256(withoutFair(root).toString()))
    }

    @Test
    fun theRegionMapLeavesTheBrainsPlayAsItWas() {
        // CTL-1000: the routes are read only (no action, no brain reads them); the save differs only by the town
        // tunables' routes and version 69: without them it is byte for byte CTL-998's (BEFORE_CTL_1000).
        val solo = Scenarios.named("solo")
        val state = World(solo.actors, seed = 1).apply { play(GameDate.DAYS_PER_YEAR) }.state
        val root = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        assertEquals(BEFORE_CTL_1000, sha256(withoutRoutes(root).toString()))
    }

    @Test
    fun theBicycleLeavesTheBrainsPlayAsItWas() {
        // CTL-1001: no brain buys, rides or repairs a vehicle; the save differs only by each player's vehicle (null),
        // the town tunables' vehicles and version 70: without them it is byte for byte CTL-1000's (BEFORE_CTL_1001).
        val solo = Scenarios.named("solo")
        val state = World(solo.actors, seed = 1).apply { play(GameDate.DAYS_PER_YEAR) }.state
        val root = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        assertEquals(BEFORE_CTL_1001, sha256(withoutVehicles(root).toString()))
    }

    @Test
    fun haulsLeaveTheBrainsPlayAsItWas() {
        // CTL-1014: the solo actors are humans, so with hauls on villagers post them too, but no brain takes, loads or
        // delivers one: every player but Today's goals (a request goal fits a board with one on it) and the rest of the
        // world are as with hauls off; only the board (a haul takes a BRING's room) and its ids differ. Worlds play hauls
        // off unless a scenario's overrides set them (World.haulsIn).
        val actors = Scenarios.named("solo").actors
        fun year(hauls: Boolean) = World(actors, seed = 1, hauls = hauls).apply { play(GameDate.DAYS_PER_YEAR) }.state
        val on = year(hauls = true)
        val off = year(hauls = false)
        assertEquals(0, off.tunables.requests.haulChancePercent)
        assertEquals(40, on.tunables.requests.haulChancePercent)
        assertTrue(on.requests.any { it.kind == RequestKind.HAUL } || on.nextRequestId != off.nextRequestId)
        assertTrue(on.requests.none { it.pickedUp } && on.requests.all { it.takenBy == null })
        assertEquals(off.players.map { it.copy(daily = null) }, on.players.map { it.copy(daily = null) })
        fun GameState.rest() =
            copy(players = emptyList(), requests = emptyList(), nextRequestId = 0, tunables = Balance.DEFAULT)
        assertEquals(off.rest(), on.rest())
        assertTrue(World.haulsIn(mapOf("requests.haulChancePercent" to JsonPrimitive(40))))
        assertTrue(!World.haulsIn(mapOf("requests.fixChancePercent" to JsonPrimitive(10))))
    }

    @Test
    fun growingPainsLeaveTheBrainsPlayAsItWas() {
        // CTL-1024: worlds play growing pains off unless a scenario's overrides set them (World.painsIn); a solo world
        // never reaches City in a season, so with them on it plays the same but for the switch.
        val actors = Scenarios.named("solo").actors
        fun season(pains: Boolean) =
            World(actors, seed = 1, pains = pains).apply { play(GameDate.DAYS_PER_SEASON) }.state
        val on = season(pains = true)
        val off = season(pains = false)
        assertTrue(on.tunables.government.town.pains.enabled)
        assertTrue(!off.tunables.government.town.pains.enabled)
        assertEquals(off.copy(tunables = Balance.DEFAULT), on.copy(tunables = Balance.DEFAULT))
        assertTrue(on.painsRunning.isEmpty() && on.lastNight?.pains == null)
        assertTrue(World.painsIn(mapOf("government.town.pains.enabled" to JsonPrimitive(true))))
        assertTrue(World.painsIn(mapOf("government.town.pains.risingCostsPercent" to JsonPrimitive(120))))
        assertTrue(!World.painsIn(mapOf("government.aiChiefBuilds" to JsonPrimitive(true))))
    }

    @Test
    fun buildingUpkeepLeavesTheBrainsPlayAsItWas() {
        // CTL-1030: worlds play building upkeep off unless a scenario's overrides set it (World.upkeepIn); a solo world
        // builds nothing that costs upkeep in a season, so with it on it plays the same but for the switch.
        val actors = Scenarios.named("solo").actors
        fun season(upkeep: Boolean) =
            World(actors, seed = 1, upkeep = upkeep).apply { play(GameDate.DAYS_PER_SEASON) }.state
        val on = season(upkeep = true)
        val off = season(upkeep = false)
        assertTrue(on.tunables.government.town.upkeep.enabled)
        assertTrue(!off.tunables.government.town.upkeep.enabled)
        assertEquals(off.copy(tunables = Balance.DEFAULT), on.copy(tunables = Balance.DEFAULT))
        assertTrue(on.closedBuildings.isEmpty() && on.lastNight?.closures == null)
        assertTrue(World.upkeepIn(mapOf("government.town.upkeep.enabled" to JsonPrimitive(true))))
        assertTrue(World.upkeepIn(mapOf("government.town.upkeep.permillePerWeek" to JsonPrimitive(10))))
        assertTrue(!World.upkeepIn(mapOf("government.town.pains.enabled" to JsonPrimitive(true))))
    }

    /**
     * [root] (a save) as version 69 wrote it: none of CTL-1001's to CTL-1014's fields (the vehicle table, the license,
     * fuel, breakdown and storm numbers, each player's vehicles, riding, license and lease, the quarry trip's cargo, the
     * night's fuel, lease, breakdowns and storm damage; CTL-1014's haul numbers and each request's to and pickedUp;
     * CTL-1017's Trades numbers, the workbench's price, each player's trades course and built furniture; CTL-1018's
     * repair numbers; CTL-1021's player mechanics' numbers and each request's fromPlayer; CTL-1023's photo XP numbers and
     * each player's photoXpToday; CTL-1024's growing pains numbers, the City projects' rows, order and townLevel,
     * painsRunning and the night's pains; CTL-1025's franchise cap and trafficSince; CTL-1026's mined kg ring, clean-up
     * turns, cleanUntil, quarry quota and each player's minedGramsToday; CTL-1028's animals' fedYesterday; its fair
     * numbers go with withoutFair's; CTL-1030's upkeep numbers, closedBuildings and the night's closures; CTL-1032's
     * barber shop starts and police and firefighter numbers; CTL-1034's Health and Tech unlock numbers).
     * withoutRoutes starts from it.
     */
    private fun withoutVehicles(root: JsonObject): JsonObject {
        val state = root.getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val government = tunables.getValue("government").jsonObject
        // CTL-1028 added the prize animal's and best stall's score numbers and their villagers.
        val fairBefore = government.getValue("town").jsonObject
        val fairVillagers = JsonObject(fairBefore.getValue("fairVillagers").jsonObject - "ANIMAL" - "STALL")
        // CTL-1032 added the barber shop's starts and the police and firefighter numbers.
        val townJobStarts = JsonObject(fairBefore.getValue("townJobStarts").jsonObject - "BARBER_SHOP")
        val town = JsonObject(
            fairBefore - "vehicles" - "pains" - "upkeep" - "fairAnimalBase" - "fairHappinessPermille" - "fairFedBonus" -
                "fairStallBase" - "fairRegularPoints" - "fairUnitsPerPoint" - "fairStallMax" - "policeTheftPercent" -
                "firefighterFirePercent" + ("fairVillagers" to fairVillagers) + ("townJobStarts" to townJobStarts),
        )
        // CTL-1024 added the City projects (rows, order and each row's townLevel).
        val city = GovernmentTunables.CITY_PROJECTS.keys.map { it.name }.toSet()
        val cityProjects = JsonObject(
            government.getValue("projects").jsonObject.filterKeys { it !in city }
                .mapValues { (_, spec) -> JsonObject(spec.jsonObject - "townLevel") },
        )
        val cityOrder = JsonArray(
            government.getValue("projectOrder").jsonArray.filter {
                it.jsonPrimitive.content !in
                    city
            },
        )
        val players = JsonArray(
            state.getValue("players").jsonArray.map {
                // CTL-1002 renamed the field to vehicles (with riding) and added the trip's cargo to mining.
                val player = it.jsonObject
                val mining = JsonObject(player.getValue("mining").jsonObject - "tripCargoKg" - "minedGramsToday")
                // CTL-1003 added the license and the day of the last test; CTL-1004 the lease and leaseEnded.
                JsonObject(
                    player - "vehicle" - "vehicles" - "riding" - "license" - "licenseTestedOn" - "lease" -
                        "leaseEnded" - "franchise" - "vehicleOrder" - "routeFranchise" - "tripsToday" - "driver" -
                        "fleet" -
                        "leasedOut" - "trades" - "photoXpToday" +
                        ("mining" to mining) +
                        // CTL-1028 added whether each animal ate yesterday.
                        (
                            "animals" to JsonArray(
                                player.getValue("animals").jsonArray.map { a ->
                                    JsonObject(a.jsonObject - "fedYesterday")
                                },
                            )
                            ) +
                        // CTL-1017 added the pieces built at a workbench to the furniture.
                        ("furniture" to JsonObject(player.getValue("furniture").jsonObject - "built")),
                )
            },
        )
        // CTL-1004 added each night's fuel and lease to the night summary's players, CTL-1005 its breakdowns and storm
        // damage.
        val lastNight = state["lastNight"]?.let { night ->
            if (night !is JsonObject) return@let night
            val nights = JsonArray(
                night.getValue("players").jsonArray.map {
                    JsonObject(
                        it.jsonObject - "fuel" - "lease" - "vehiclesBroke" - "vehicleDamage" - "vehicleArrived" -
                            "driver" - "boundary",
                    )
                },
            )
            // CTL-1024 added the night's growing pains.
            // CTL-1030 added the night's building closures.
            JsonObject(night - "pains" - "closures" + ("players" to nights))
        }
        // CTL-1008 added the terminal (its numbers sit in the vehicle tunables, each player's franchise above).
        // CTL-1013 added the lease offers (each player's fleet and leasedOut above, the night's boundary).
        // CTL-1014 added the haul numbers to the request tunables and to / pickedUp to each request (worlds play hauls
        // off, so none is on the board).
        // CTL-1018 added the repair numbers to the request tunables; CTL-1021 the player mechanics' (vehicleRepair*)
        // and each request's fromPlayer.
        val requestTunables = JsonObject(
            tunables.getValue("requests").jsonObject.filterKeys {
                !it.startsWith("haul") && !it.startsWith("repair") && !it.startsWith("vehicleRepair")
            },
        )
        val requests = JsonArray(
            state.getValue("requests").jsonArray.map { JsonObject(it.jsonObject - "to" - "pickedUp" - "fromPlayer") },
        )
        // CTL-1017 added the Trades numbers and the workbench's price to the furniture tunables.
        val furniture = tunables.getValue("furniture").jsonObject
        val prices = JsonObject(furniture.getValue("prices").jsonObject - FurnitureKind.WORKBENCH.name)
        val furnitureTunables = JsonObject(furniture - "trades" + ("prices" to prices))
        // CTL-1023 added the photo XP numbers to the photo tunables (each player's photoXpToday above).
        val photoTunables = JsonObject(
            tunables.getValue("photos").jsonObject.filterKeys { !it.startsWith("tech") } - "photoXp" - "photoXpPerDay" -
                "readerPhotoXp" - "contestXp",
        )
        // CTL-1034 added the Health unlocks' numbers to the drama tunables (the Tech ones to the photo tunables above).
        val dramaTunables = tunables["drama"]?.let { d ->
            JsonObject(d.jsonObject.filterKeys { !it.startsWith("health") })
        }
        val governmentBefore = JsonObject(
            government + ("town" to town) + ("projects" to cityProjects) + ("projectOrder" to cityOrder),
        )
        val stripped =
            state - "terminal" - "leaseOffers" - "painsRunning" - "franchiseCap" - "trafficSince" - "minedKg" -
                "cleanUpJoins" - "cleanUntil" - "quarryQuota" - "closedBuildings" +
                ("players" to players) + ("requests" to requests) +
                listOfNotNull(lastNight?.let { "lastNight" to it }) +
                (
                    "tunables" to JsonObject(
                        tunables + ("government" to governmentBefore) +
                            ("requests" to requestTunables) + ("furniture" to furnitureTunables) +
                            ("photos" to photoTunables) + listOfNotNull(dramaTunables?.let { "drama" to it }),
                    )
                    )
        return JsonObject(root + ("version" to JsonPrimitive(69)) + ("state" to JsonObject(stripped)))
    }

    /** [root] (a save) as version 68 wrote it: none of CTL-1000's fields. withoutFair starts from it. */
    private fun withoutRoutes(newer: JsonObject): JsonObject {
        val root = withoutVehicles(newer)
        val state = root.getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val government = tunables.getValue("government").jsonObject
        val town = JsonObject(government.getValue("town").jsonObject - "routes")
        val stripped =
            state + ("tunables" to JsonObject(tunables + ("government" to JsonObject(government + ("town" to town)))))
        return JsonObject(root + ("version" to JsonPrimitive(68)) + ("state" to JsonObject(stripped)))
    }

    /** [root] (a save) as version 67 wrote it: none of CTL-998's fields. withoutLegacy starts from it. */
    private fun withoutFair(newer: JsonObject): JsonObject {
        val root = withoutRoutes(newer)
        val saved = root.getValue("state").jsonObject - "fairEntries" - "fairWonOn"
        val night = saved["lastNight"] as? JsonObject
        val state = if (night == null) saved else saved + ("lastNight" to JsonObject(night - "fair"))
        val tunables = state.getValue("tunables").jsonObject
        val government = tunables.getValue("government").jsonObject
        val town = JsonObject(
            government.getValue("town").jsonObject.filterKeys { !it.startsWith("fair") && it != "regionalFairDay" },
        )
        val stripped =
            state + ("tunables" to JsonObject(tunables + ("government" to JsonObject(government + ("town" to town)))))
        return JsonObject(root + ("version" to JsonPrimitive(67)) + ("state" to JsonObject(stripped)))
    }

    /** [root] (a save) as version 66 wrote it: none of CTL-997's fields. withoutTownLevels starts from it. */
    private fun withoutLegacy(root: JsonObject): JsonObject {
        val legacy = GovernmentTunables.LEGACY_PROJECTS.keys.map { it.name }.toSet()
        val state = withoutFair(root).getValue("state").jsonObject - "legacyDonors"
        val tunables = state.getValue("tunables").jsonObject
        val government = tunables.getValue("government").jsonObject
        val town = JsonObject(government.getValue("town").jsonObject - "legacyDemandPercent" - "legacyFromYear")
        val projects = JsonObject(government.getValue("projects").jsonObject.filterKeys { it !in legacy })
        val order =
            JsonArray(government.getValue("projectOrder").jsonArray.filter { it.jsonPrimitive.content !in legacy })
        val newGovernment =
            JsonObject(government + ("town" to town) + ("projects" to projects) + ("projectOrder" to order))
        val stripped = state + ("tunables" to JsonObject(tunables + ("government" to newGovernment)))
        return JsonObject(root + ("version" to JsonPrimitive(66)) + ("state" to JsonObject(stripped)))
    }

    /** [root] (a save) as version 65 wrote it: none of CTL-995's fields. withoutRanks starts from it. */
    private fun withoutTownLevels(root: JsonObject): JsonObject {
        val state = withoutLegacy(root).getValue("state").jsonObject - "townLevel" - "townLevelSince" - "growthPace"
        val tunables = state.getValue("tunables").jsonObject
        val government = tunables.getValue("government").jsonObject
        val town = JsonObject(
            government.getValue("town").jsonObject.filterKeys { it == "rankPesos" },
        )
        val projects = JsonObject(
            government.getValue("projects").jsonObject.mapValues { (_, spec) ->
                JsonObject(spec.jsonObject - "legacy")
            },
        )
        val newGovernment = JsonObject(government + ("town" to town) + ("projects" to projects))
        val lastNight = state["lastNight"]?.let { night ->
            if (night !is JsonObject) night else JsonObject(night - "townLevelUp")
        }
        val stripped = state + ("tunables" to JsonObject(tunables + ("government" to newGovernment))) +
            listOfNotNull(lastNight?.let { "lastNight" to it })
        return JsonObject(root + ("version" to JsonPrimitive(65)) + ("state" to JsonObject(stripped)))
    }

    /** [root] (a save) as version 64 wrote it: none of CTL-994's fields. withoutBoardTrades starts from it. */
    private fun withoutRanks(root: JsonObject): JsonObject {
        val state = withoutTownLevels(root).getValue("state").jsonObject
        val players = JsonArray(
            state.getValue("players").jsonArray.map { player ->
                val p = player.jsonObject - "rank"
                val inbox = p["inbox"]?.let { box ->
                    JsonArray(
                        box.jsonArray.filter {
                            (it.jsonObject["kind"] as? JsonPrimitive)?.content != "RANK_UP"
                        },
                    )
                }
                JsonObject(p + listOfNotNull(inbox?.let { "inbox" to it }))
            },
        )
        val tunables = state.getValue("tunables").jsonObject
        val government = JsonObject(tunables.getValue("government").jsonObject - "town")
        val lastNight = state["lastNight"]?.let { night ->
            if (night !is JsonObject) return@let night
            val nights = JsonArray(night.getValue("players").jsonArray.map { JsonObject(it.jsonObject - "rankUp") })
            JsonObject(night + ("players" to nights))
        }
        val stripped = state + ("players" to players) +
            ("tunables" to JsonObject(tunables + ("government" to government))) +
            listOfNotNull(lastNight?.let { "lastNight" to it })
        return JsonObject(root + ("version" to JsonPrimitive(64)) + ("state" to JsonObject(stripped)))
    }

    /** [root] (a save) as version 63 wrote it: none of CTL-989's fields. withoutHelpers starts from it. */
    private fun withoutBoardTrades(root: JsonObject): JsonObject {
        val state = withoutRanks(root).getValue("state").jsonObject
        val players = JsonArray(
            state.getValue("players").jsonArray.map { JsonObject(it.jsonObject - "boardTradesToday") },
        )
        val lastNight = state["lastNight"]?.let { night ->
            if (night !is JsonObject) return@let night
            val nights =
                JsonArray(night.getValue("players").jsonArray.map { JsonObject(it.jsonObject - "boardTrades") })
            JsonObject(night + ("players" to nights))
        }
        val stripped = state + ("players" to players) + listOfNotNull(lastNight?.let { "lastNight" to it })
        return JsonObject(root + ("version" to JsonPrimitive(63)) + ("state" to JsonObject(stripped)))
    }

    /** [root] (a save) as version 62 wrote it: none of CTL-980's fields. withoutAway starts from it. */
    private fun withoutHelpers(root: JsonObject): JsonObject {
        val state = withoutBoardTrades(root).getValue("state").jsonObject
        val players = JsonArray(
            state.getValue("players").jsonArray.map {
                JsonObject(it.jsonObject - "helpers" - "lastListed" - "awayNights")
            },
        )
        val tunables = JsonObject(state.getValue("tunables").jsonObject - "helpers")
        val lastNight = state["lastNight"]?.let { night ->
            if (night !is JsonObject) return@let night
            val nights = JsonArray(night.getValue("players").jsonArray.map { JsonObject(it.jsonObject - "helpers") })
            JsonObject(night + ("players" to nights))
        }
        val stripped = state + ("players" to players) + ("tunables" to tunables) +
            listOfNotNull(lastNight?.let { "lastNight" to it })
        return JsonObject(root + ("version" to JsonPrimitive(62)) + ("state" to JsonObject(stripped)))
    }

    /** [root] (a save) as version 61 wrote it: none of CTL-979's fields. withoutJoining starts from it. */
    private fun withoutAway(root: JsonObject): JsonObject {
        val state = withoutHelpers(root).getValue("state").jsonObject
        val players = JsonArray(state.getValue("players").jsonArray.map { JsonObject(it.jsonObject - "away") })
        return JsonObject(
            root + ("version" to JsonPrimitive(61)) + ("state" to JsonObject(state + ("players" to players))),
        )
    }

    /** [root] (a save) as version 60 wrote it: none of CTL-978's fields. withoutNextGeneration starts from it. */
    private fun withoutJoining(root: JsonObject): JsonObject {
        val state = withoutAway(root).getValue("state").jsonObject
        val players = JsonArray(
            state.getValue("players").jsonArray.map { JsonObject(it.jsonObject - "deviceId" - "look" - "pronoun") },
        )
        return JsonObject(
            root + ("version" to JsonPrimitive(60)) +
                ("state" to JsonObject(state - "hostDeviceId" - "banned" - "maxPlayers" + ("players" to players))),
        )
    }

    /** [root] (a save) as version 59 wrote it: none of CTL-973's fields. withoutYoungAdults starts from it. */
    private fun withoutNextGeneration(root: JsonObject): JsonObject {
        val state = withoutJoining(root).getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val family = tunables["family"]?.let {
            JsonObject(it.jsonObject - "inheritPercent" - "retireFriendshipPercent" - "retireReputationPercent")
        }
        val older = if (family == null) tunables else JsonObject(tunables + ("family" to family))
        val players = JsonArray(
            state.getValue("players").jsonArray.map { player ->
                val p = player.jsonObject - "generation" - "elders"
                val fam = p["family"]?.jsonObject
                JsonObject(if (fam == null) p else p + ("family" to JsonObject(fam - "lastChildNumber")))
            },
        )
        return JsonObject(
            root + ("version" to JsonPrimitive(59)) +
                ("state" to JsonObject(state + ("tunables" to older) + ("players" to players))),
        )
    }

    /** [root] (a save) as version 58 wrote it: none of CTL-971's fields. withoutCrafting starts from it. */
    private fun withoutYoungAdults(root: JsonObject): JsonObject {
        val state = withoutNextGeneration(root).getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val family = tunables["family"]?.let { JsonObject(it.jsonObject - "ownLifeReputation" - "letterPesos") }
        val older = if (family == null) tunables else JsonObject(tunables + ("family" to family))
        return JsonObject(
            root + ("version" to JsonPrimitive(58)) + ("state" to JsonObject(state + ("tunables" to older))),
        )
    }

    /** [root] (a save) as version 57 wrote it: none of CTL-969's fields. withoutPosts starts from it. */
    private fun withoutCrafting(root: JsonObject): JsonObject {
        val state = withoutYoungAdults(root).getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val relationships = tunables["relationships"]?.let { JsonObject(it.jsonObject - "crafted") }
        val stalls = tunables["festivalStalls"]?.let { JsonObject(it.jsonObject - "craftedPool" - "craftedFiestaPool") }
        val older = JsonObject(
            tunables +
                listOfNotNull(relationships?.let { "relationships" to it }, stalls?.let { "festivalStalls" to it }),
        )
        return JsonObject(
            root + ("version" to JsonPrimitive(57)) + ("state" to JsonObject(state + ("tunables" to older))),
        )
    }

    /** [root] (a save) as version 56 wrote it: none of CTL-967's fields. withoutFire starts from it. */
    private fun withoutPosts(root: JsonObject): JsonObject {
        val state = withoutCrafting(root).getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val postNumbers = setOf("postMinReputation", "postShiftPesos", "postReputationShifts", "postShiftStarts")
        val government = tunables["government"]?.let { g -> JsonObject(g.jsonObject.filterKeys { it !in postNumbers }) }
        val players = JsonArray(
            state.getValue("players").jsonArray.map {
                JsonObject(it.jsonObject - "post" - "postShifts" - "postPayDue")
            },
        )
        val lastNight = state["lastNight"]?.let { night ->
            if (night is JsonObject) {
                val nightPlayers = night["players"]?.jsonArray?.map { JsonObject(it.jsonObject - "postPay") }
                val flags = JsonObject(night - "watchOnDuty" - "healthDeskOpen")
                if (nightPlayers == null) flags else JsonObject(flags + ("players" to JsonArray(nightPlayers)))
            } else {
                night
            }
        }
        val before = JsonObject(
            (state - "onDuty") + ("players" to players) +
                listOfNotNull(
                    government?.let { "tunables" to JsonObject(tunables + ("government" to it)) },
                    lastNight?.let { "lastNight" to it },
                ),
        )
        return JsonObject(root + ("version" to JsonPrimitive(56)) + ("state" to before))
    }

    /** [root] (a save) as version 55 wrote it: none of CTL-965's fields. withoutDeepCave starts from it. */
    private fun withoutFire(root: JsonObject): JsonObject {
        val state = withoutPosts(root).getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val fireNumbers = setOf(
            "fireChancePercent",
            "fireDryPercent",
            "fireCookedPercent",
            "extinguisherPrice",
            "scorchStamina",
            "fireRepairMinutes",
            "fireRepairPesos",
        )
        val drama = tunables["drama"]?.let { d -> JsonObject(d.jsonObject.filterKeys { it !in fireNumbers }) }
        val players = JsonArray(
            state.getValue("players").jsonArray.map {
                JsonObject(it.jsonObject - "extinguisher" - "scorched" - "cookedOn")
            },
        )
        val lastNight = state["lastNight"]?.let { night ->
            if (night is JsonObject) {
                val nightPlayers = night["players"]?.jsonArray?.map { JsonObject(it.jsonObject - "fire") }
                if (nightPlayers == null) night else JsonObject(night + ("players" to JsonArray(nightPlayers)))
            } else {
                night
            }
        }
        val before = JsonObject(
            state + ("players" to players) +
                listOfNotNull(
                    drama?.let { "tunables" to JsonObject(tunables + ("drama" to it)) },
                    lastNight?.let { "lastNight" to it },
                ),
        )
        return JsonObject(root + ("version" to JsonPrimitive(55)) + ("state" to before))
    }

    /** [root] (a save) as version 54 wrote it: none of CTL-962's mining numbers. withoutScandals starts from it. */
    private fun withoutDeepCave(root: JsonObject): JsonObject {
        val state = withoutFire(root).getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val mining = tunables.getValue("mining").jsonObject
        val deepGoods = setOf("gold_ore", "jade", "shell_fossil", "fern_fossil")
        fun withoutDeepGoods(key: String) =
            key to JsonArray(mining.getValue(key).jsonArray.filter { it.jsonPrimitive.content !in deepGoods })
        val older = JsonObject(
            mining - "wholeFinds" - "brainMaxFloor" + mapOf(
                "floors" to JsonPrimitive(20),
                "floorBands" to JsonArray(
                    mining.getValue("floorBands").jsonArray.filter {
                        it.jsonObject.getValue("fromFloor").jsonPrimitive.content.toInt() <= 20
                    },
                ),
                withoutDeepGoods("junkshopBuys"),
                withoutDeepGoods("junkshopReducedGoods"),
                "bars" to JsonObject(mining.getValue("bars").jsonObject - "gold_ore"),
            ),
        )
        val before = JsonObject(state + ("tunables" to JsonObject(tunables + ("mining" to older))))
        return JsonObject(root + ("version" to JsonPrimitive(54)) + ("state" to before))
    }

    /** [root] (a save) as version 53 wrote it: none of CTL-958's fields. withoutLostThings starts from it. */
    private fun withoutScandals(root: JsonObject): JsonObject {
        val state = withoutDeepCave(root).getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val newNumbers = setOf(
            "skimPercent",
            "skimDelayDays",
            "aiSkimChancePercent",
            "scandalLeadDays",
            "scandalFairPieces",
            "scandalStrongPieces",
            "scandalPayPercent",
            "finePercent",
            "scandalReputation",
            "scandalSalesDays",
            "scandalDemandPercent",
            "aiCaughtLimit",
        )
        val drama = tunables["drama"]?.let { d -> JsonObject(d.jsonObject.filterKeys { it !in newNumbers }) }
        val players = JsonArray(state.getValue("players").jsonArray.map { JsonObject(it.jsonObject - "scandalUntil") })
        val offices = state["offices"]?.let { JsonObject(it.jsonObject - "caught") }
        val book = state["fundBook"]?.jsonObject?.let { b ->
            val entries = b["entries"]?.jsonArray?.map { JsonObject(it.jsonObject - "receipt") }
            if (entries == null) b else JsonObject(b + ("entries" to JsonArray(entries)))
        }
        val lastNight = state["lastNight"]?.let { night ->
            if (night is JsonObject) JsonObject(night - "hearing") else night
        }
        val before = JsonObject(
            state - "scandals" + ("players" to players) +
                listOfNotNull(
                    drama?.let { "tunables" to JsonObject(tunables + ("drama" to it)) },
                    offices?.let { "offices" to it },
                    book?.let { "fundBook" to it },
                    lastNight?.let { "lastNight" to it },
                ),
        )
        return JsonObject(root + ("version" to JsonPrimitive(53)) + ("state" to before))
    }

    /** [root] (a save) as version 52 wrote it: none of CTL-957's numbers. withoutDrama starts from it. */
    private fun withoutLostThings(root: JsonObject): JsonObject {
        val state = withoutScandals(root).getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val newNumbers = setOf(
            "lostChancePercent",
            "findPayMin",
            "findPayMax",
            "findDueDaysMin",
            "findDueDaysMax",
            "findMinutes",
            "findStamina",
            "findXp",
        )
        val drama = tunables["drama"]?.let { d -> JsonObject(d.jsonObject.filterKeys { it !in newNumbers }) }
        val before = if (drama ==
            null
        ) {
            state
        } else {
            JsonObject(state + ("tunables" to JsonObject(tunables + ("drama" to drama))))
        }
        return JsonObject(root + ("version" to JsonPrimitive(52)) + ("state" to before))
    }

    /** [root] (a save) as version 51 wrote it: none of CTL-956's fields. withoutPhotoContest starts from it. */
    private fun withoutDrama(root: JsonObject): JsonObject {
        val state = withoutLostThings(root).getValue("state").jsonObject
        val players =
            JsonArray(state.getValue("players").jsonArray.map { JsonObject(it.jsonObject - "doorLock" - "sick") })
        val tunables = JsonObject(state.getValue("tunables").jsonObject - "drama")
        val lastNight = state["lastNight"]?.let { night ->
            if (night is JsonObject) {
                val nightPlayers = night["players"]?.jsonArray?.map { JsonObject(it.jsonObject - "theft" - "sick") }
                if (nightPlayers == null) night else JsonObject(night + ("players" to JsonArray(nightPlayers)))
            } else {
                night
            }
        }
        val before = JsonObject(
            state + ("players" to players) + ("tunables" to tunables) +
                listOfNotNull(lastNight?.let { "lastNight" to it }),
        )
        return JsonObject(root + ("version" to JsonPrimitive(51)) + ("state" to before))
    }

    /** [root] (a save) as version 50 wrote it: none of CTL-951's fields. withoutPhotos starts from it. */
    private fun withoutPhotoContest(root: JsonObject): JsonObject {
        val state = withoutDrama(root).getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val oldPhotoNumbers = setOf("albumMax", "maxStickers", "frameSmallPesos", "frameLargePesos")
        val photos = JsonObject(tunables.getValue("photos").jsonObject.filterKeys { it in oldPhotoNumbers })
        val lastNight = state["lastNight"]?.let { night ->
            if (night is JsonObject) JsonObject(night - "photoContest" - "readerPhoto") else night
        }
        val before = JsonObject(
            state - "photoEntries" - "hallPhoto" - "dailyEntries" - "readerPhoto" +
                ("tunables" to JsonObject(tunables + ("photos" to photos))) +
                listOfNotNull(lastNight?.let { "lastNight" to it }),
        )
        return JsonObject(root + ("version" to JsonPrimitive(50)) + ("state" to before))
    }

    @Test
    fun photosLeaveTheBrainsPlayAsItWas() {
        // CTL-950: no brain takes, deletes or frames a photo; the save differs only by each player's `album`,
        // `photosTaken` and furniture `framed`, `framing` and `nextFrame`, the night's players' `framesArrived`, the
        // `photos` tunables and version 50: without them it is byte for byte CTL-949's (BEFORE_CTL_950).
        val solo = Scenarios.named("solo")
        val state = World(solo.actors, seed = 1).apply { play(GameDate.DAYS_PER_YEAR) }.state
        assertTrue(state.players.all { it.album.isEmpty() && it.furniture.framed.isEmpty() })
        val root = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        assertEquals(BEFORE_CTL_950, sha256(withoutPhotos(root).toString()))
    }

    /** [root] (a save) as version 49 wrote it: none of CTL-950's fields. withoutPlaques starts from it. */
    private fun withoutPhotos(root: JsonObject): JsonObject {
        val state = withoutPhotoContest(root).getValue("state").jsonObject
        val players = JsonArray(
            state.getValue("players").jsonArray.map { p ->
                val furniture = JsonObject(
                    p.jsonObject.getValue("furniture").jsonObject - "framed" - "framing" - "nextFrame",
                )
                JsonObject(p.jsonObject - "album" - "photosTaken" + ("furniture" to furniture))
            },
        )
        val tunables = JsonObject(state.getValue("tunables").jsonObject - "photos")
        val lastNight = state["lastNight"]?.let { night ->
            if (night is JsonObject) {
                val nightPlayers = night["players"]?.jsonArray?.map { JsonObject(it.jsonObject - "framesArrived") }
                if (nightPlayers == null) night else JsonObject(night + ("players" to JsonArray(nightPlayers)))
            } else {
                night
            }
        }
        val before = JsonObject(
            state + ("players" to players) + ("tunables" to tunables) +
                listOfNotNull(lastNight?.let { "lastNight" to it }),
        )
        return JsonObject(root + ("version" to JsonPrimitive(49)) + ("state" to before))
    }

    @Test
    fun thePlaquesLeaveTheBrainsPlayAsItWas() {
        // CTL-949: plaques have no effect and no brain looks at them; the save differs only by each player's `plaques`,
        // the night's players' `plaques` and version 49: without them it is byte for byte CTL-947's (BEFORE_CTL_949).
        val solo = Scenarios.named("solo")
        val state = World(solo.actors, seed = 1).apply { play(GameDate.DAYS_PER_YEAR) }.state
        val root = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        assertEquals(BEFORE_CTL_949, sha256(withoutPlaques(root).toString()))
    }

    /** [root] (a save) as version 48 wrote it: no player `plaques`, none in the night's players. withoutFiesta starts from it. */
    private fun withoutPlaques(root: JsonObject): JsonObject {
        val state = withoutPhotos(root).getValue("state").jsonObject
        val players = JsonArray(state.getValue("players").jsonArray.map { JsonObject(it.jsonObject - "plaques") })
        val lastNight = state["lastNight"]?.let { night ->
            if (night is JsonObject) {
                val nightPlayers = night["players"]?.jsonArray?.map { JsonObject(it.jsonObject - "plaques") }
                if (nightPlayers == null) night else JsonObject(night + ("players" to JsonArray(nightPlayers)))
            } else {
                night
            }
        }
        val before = JsonObject(state + ("players" to players) + listOfNotNull(lastNight?.let { "lastNight" to it }))
        return JsonObject(root + ("version" to JsonPrimitive(48)) + ("state" to before))
    }

    /**
     * [root] (a save) as version 47 wrote it: none of CTL-947's state, the offices' treasurer, the Fund book entries'
     * `approvedBy`, the night's fields or the government's numbers. withoutBook starts from it.
     */
    private fun withoutFiesta(root: JsonObject): JsonObject {
        val state = withoutPlaques(root).getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val government = JsonObject(
            tunables.getValue("government").jsonObject - setOf(
                "fiestaBudgetMaxPesos",
                "fiestaBudgetStepPesos",
                "fiestaDemandPercentPer500",
                "startingTreasurer",
                "treasurerMinReputation",
                "treasurerSalaryPesos",
                "recallAskers",
                "recallDays",
            ),
        )
        val offices = JsonObject(state.getValue("offices").jsonObject - "treasurer")
        val book = state.getValue("fundBook").jsonObject
        val entries = JsonArray(book.getValue("entries").jsonArray.map { JsonObject(it.jsonObject - "approvedBy") })
        val lastNight = state["lastNight"]?.let { night ->
            if (night is JsonObject) JsonObject(night - "recall" - "fiestaPaid") else night
        }
        val before = JsonObject(
            state - setOf("fiestaBudget", "fiestaSpent", "recall", "recallAskers", "lastElection") +
                ("tunables" to JsonObject(tunables + ("government" to government))) +
                ("offices" to offices) +
                ("fundBook" to JsonObject(book + ("entries" to entries))) +
                listOfNotNull(lastNight?.let { "lastNight" to it }),
        )
        return JsonObject(root + ("version" to JsonPrimitive(47)) + ("state" to before))
    }

    /** [root] (a save) as version 46 wrote it: no player `book` or `setsComplete`, no `collection` tunables. */
    private fun withoutBook(root: JsonObject): JsonObject {
        val state = withoutFiesta(root).getValue("state").jsonObject
        val players = JsonArray(
            state.getValue("players").jsonArray.map { JsonObject(it.jsonObject - "book" - "setsComplete") },
        )
        val tunables = JsonObject(state.getValue("tunables").jsonObject - "collection")
        val before = JsonObject(state + ("players" to players) + ("tunables" to tunables))
        return JsonObject(root + ("version" to JsonPrimitive(46)) + ("state" to before))
    }

    /**
     * [root] (a save) as version 45 wrote it: no `stories`, no player `reporter` or `harvestMark` and no `news`
     * tunables. withoutCouncil starts from it.
     */
    private fun withoutNews(root: JsonObject): JsonObject {
        val state = withoutBook(root).getValue("state").jsonObject
        val players = JsonArray(
            state.getValue("players").jsonArray.map { JsonObject(it.jsonObject - "reporter" - "harvestMark") },
        )
        val tunables = JsonObject(state.getValue("tunables").jsonObject - "news")
        val before = JsonObject(state - "stories" + ("players" to players) + ("tunables" to tunables))
        return JsonObject(root + ("version" to JsonPrimitive(45)) + ("state" to before))
    }

    @Test
    fun theCouncilLeavesTheBrainsPlayAsItWas() {
        // CTL-938: no brain proposes or votes and no player holds an office, so every rate stays at 100% and the AI
        // Chief never asks the council; the save differs only by `rates`, `pendingRates`, `proposal`, `nextProposalId`,
        // `chosenProject`, `skippedOnce`, the night's `councilVote` and `newRates`, the government's new numbers and
        // version 45: without them it is byte for byte CTL-936's (BEFORE_CTL_938).
        val solo = Scenarios.named("solo")
        val state = World(solo.actors, seed = 1).apply { play(GameDate.DAYS_PER_YEAR) }.state
        assertTrue(state.rates.values.all { it == 100 } && state.pendingRates.isEmpty())
        assertEquals(null, state.proposal)
        assertEquals(1, state.nextProposalId)
        val root = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        assertEquals(BEFORE_CTL_938, sha256(withoutCouncil(root).toString()))
    }

    /**
     * [root] (a save) as version 44 wrote it: none of CTL-938's state, night summary fields or government numbers.
     * withoutOffices starts from it.
     */
    private fun withoutCouncil(root: JsonObject): JsonObject {
        val state = withoutNews(root).getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val government = JsonObject(
            tunables.getValue("government").jsonObject - setOf(
                "rateStepPercent",
                "rateMinPercent",
                "rateMaxPercent",
                "aiYesProsperity",
                "aiRaiseBelowFund",
                "rateReputationPerStep",
            ),
        )
        val lastNight = state["lastNight"]?.let { night ->
            if (night is JsonObject) JsonObject(night - "councilVote" - "newRates") else night
        }
        val before = JsonObject(
            state - setOf("rates", "pendingRates", "proposal", "nextProposalId", "chosenProject", "skippedOnce") +
                ("tunables" to JsonObject(tunables + ("government" to government))) +
                listOfNotNull(lastNight?.let { "lastNight" to it }),
        )
        return JsonObject(root + ("version" to JsonPrimitive(44)) + ("state" to before))
    }

    @Test
    fun officesLeaveTheBrainsPlayAsItWas() {
        // CTL-936: no brain files or votes, so no election is held and no player holds an office (no honorarium); the
        // save differs only by `offices`, each player's `office` (null), the night's `election` (null), the government's
        // new numbers and version 44: without them it is byte for byte CTL-934's (BEFORE_CTL_936).
        val solo = Scenarios.named("solo")
        val state = World(solo.actors, seed = 1).apply { play(GameDate.DAYS_PER_YEAR) }.state
        assertTrue(state.offices.candidates.isEmpty())
        assertEquals(GameDate.DAYS_PER_YEAR * 2, state.offices.termEnds)
        assertTrue(state.players.all { it.office == null && (it.flowsSeason[MoneyFlow.HONORARIUM] ?: 0L) == 0L })
        val root = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        assertEquals(BEFORE_CTL_936, sha256(withoutOffices(root).toString()))
    }

    /**
     * [root] (a save) as version 43 wrote it: no `offices`, no player `office`, no `election` in the night summary and
     * the government tunables without CTL-936's numbers. withoutFundBook starts from it.
     */
    private fun withoutOffices(root: JsonObject): JsonObject {
        val state = withoutCouncil(root).getValue("state").jsonObject
        val players = JsonArray(state.getValue("players").jsonArray.map { JsonObject(it.jsonObject - "office") })
        val tunables = state.getValue("tunables").jsonObject
        val government = JsonObject(
            tunables.getValue("government").jsonObject.filterKeys {
                it in setOf("projects", "projectOrder", "fundReservePesos", "aiChiefBuilds", "donationReputationPesos")
            },
        )
        val lastNight = state["lastNight"]?.let { night ->
            if (night is JsonObject) JsonObject(night - "election") else night
        }
        val before = JsonObject(
            state - "offices" + ("players" to players) +
                ("tunables" to JsonObject(tunables + ("government" to government))) +
                listOfNotNull(lastNight?.let { "lastNight" to it }),
        )
        return JsonObject(root + ("version" to JsonPrimitive(43)) + ("state" to before))
    }

    /** [root] (a save) as version 42 wrote it: no `fundBook` (CTL-934). withoutTownProjects starts from it. */
    private fun withoutFundBook(root: JsonObject): JsonObject {
        val state = withoutOffices(root).getValue("state").jsonObject
        return JsonObject(root + ("version" to JsonPrimitive(42)) + ("state" to JsonObject(state - "fundBook")))
    }

    /**
     * [root] (a save) as version 41 wrote it: no `government` tunables, no `townProject` and no `projectFinished` in the
     * night summary (CTL-932). withoutRoastPig starts from it.
     */
    private fun withoutTownProjects(root: JsonObject): JsonObject {
        val state = withoutFundBook(root).getValue("state").jsonObject
        val tunables = JsonObject(state.getValue("tunables").jsonObject - "government")
        val lastNight = state["lastNight"]?.let { night ->
            if (night is JsonObject) JsonObject(night - "projectFinished") else night
        }
        val before = JsonObject(
            state - "townProject" + ("tunables" to tunables) + listOfNotNull(lastNight?.let { "lastNight" to it }),
        )
        return JsonObject(root + ("version" to JsonPrimitive(41)) + ("state" to before))
    }

    @Test
    fun theRomanceCandidatesLeaveTheBrainsPlayAsItWas() {
        // CTL-897: thirteen villagers are present, so a request's requester is rolled among thirteen instead of seven
        // (one draw either way, so the item, count, pay and days after it are the same). No brain takes a request, so
        // the play is unchanged: with each request's requester left out the save is byte for byte CTL-896's.
        val solo = Scenarios.named("solo")
        val state = World(solo.actors, seed = 1).apply { play(GameDate.DAYS_PER_YEAR) }.state
        assertTrue(state.requests.any { r -> r.requester in Villagers.ROMANCE.map { it.id } }, "the six post too")
        val root = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        assertEquals(BEFORE_CTL_897, sha256(withoutDating(withoutRequesters(root)).toString()))
    }

    @Test
    fun theLastSevenLeaveTheBrainsPlayAsItWas() {
        // CTL-920: all twenty villagers are present, so a request's requester is rolled among twenty instead of
        // thirteen (one draw either way, as CTL-897's). No brain takes a request, talks, gives gifts or enters a
        // contest, so the play is unchanged: with each request's requester left out the save is byte for byte
        // CTL-919's (BEFORE_CTL_920).
        val solo = Scenarios.named("solo")
        val state = World(solo.actors, seed = 1).apply { play(GameDate.DAYS_PER_YEAR) }.state
        val lastSeven = setOf("rosa", "ben", "lita", "tomas", "iris", "joy", "nora")
        val root = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        assertEquals(BEFORE_CTL_920, sha256(withoutRequesters(withoutPantry(root)).toString()))
        assertTrue(state.requests.any { it.requester in lastSeven }, "the seven post too")
    }

    @Test
    fun datingLeavesTheBrainsPlayAsItWas() {
        // CTL-899: no brain buys or makes a bracelet, gives jewelry or goes on a date, so nobody dates; without the new
        // `relationships` numbers, each player's `partner` (null) and save version 31 the save is byte for byte
        // CTL-898's (BEFORE_CTL_899).
        val solo = Scenarios.named("solo")
        val state = World(solo.actors, seed = 1).apply { play(GameDate.DAYS_PER_YEAR) }.state
        assertTrue(state.players.all { it.partner == null })
        assertTrue(state.players.all { (it.flowsSeason[MoneyFlow.JEWELRY] ?: 0L) == 0L })
        val root = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        assertEquals(BEFORE_CTL_899, sha256(withoutRequesters(withoutDating(root)).toString()))
    }

    @Test
    fun ringsLeaveTheBrainsPlayAsItWas() {
        // CTL-901: no brain buys, makes or orders a ring or the bands, proposes or breaks up, so nobody is engaged and
        // no bands wait; without the ring numbers in `relationships`, each player's `engaged` and `bandsOrder` (null)
        // and save version 32 the save is byte for byte CTL-900's (BEFORE_CTL_901).
        val solo = Scenarios.named("solo")
        val state = World(solo.actors, seed = 1).apply { play(GameDate.DAYS_PER_YEAR) }.state
        assertTrue(state.players.all { it.engaged == null && it.bandsOrder == null && it.partner == null })
        assertTrue(state.players.all { (it.flowsSeason[MoneyFlow.JEWELRY] ?: 0L) == 0L })
        val root = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        assertEquals(BEFORE_CTL_901, sha256(withoutRequesters(withoutRings(root)).toString()))
    }

    @Test
    fun weddingsLeaveTheBrainsPlayAsItWas() {
        // CTL-902: no brain sets a wedding day or holds a wedding, so nobody marries and the fine ring's demand never
        // fires; without the wedding numbers in `relationships`, each player's `spouse` (null), the night's
        // `spouseMovedIn` (false) and save version 33 the save is byte for byte CTL-901's (BEFORE_CTL_902).
        val solo = Scenarios.named("solo")
        val state = World(solo.actors, seed = 1).apply { play(GameDate.DAYS_PER_YEAR) }.state
        assertTrue(state.players.all { it.spouse == null && it.engaged == null })
        val root = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        assertEquals(BEFORE_CTL_902, sha256(withoutRequesters(withoutWedding(root)).toString()))
    }

    @Test
    fun choresLeaveTheBrainsPlayAsItWas() {
        // CTL-905: no brain marries, so nobody asks a chore or separates and no morning has a chore; without
        // `choreHour` in `relationships`, each player's `morning` (null) and save version 34 the save is byte for byte
        // CTL-904's (BEFORE_CTL_905).
        val solo = Scenarios.named("solo")
        val state = World(solo.actors, seed = 1).apply { play(GameDate.DAYS_PER_YEAR) }.state
        assertTrue(state.players.all { it.spouse == null && it.morning == null })
        val root = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        assertEquals(BEFORE_CTL_905, sha256(withoutRequesters(withoutChores(root)).toString()))
    }

    @Test
    fun familiesLeaveTheBrainsPlayAsItWas() {
        // CTL-915: no brain starts a family; the save differs only by `family` in the tunables and in each player and
        // version 36: without them it is byte for byte CTL-907's (BEFORE_CTL_915).
        val solo = Scenarios.named("solo")
        val state = World(solo.actors, seed = 1).apply { play(GameDate.DAYS_PER_YEAR) }.state
        assertTrue(state.players.all { it.family == Family() })
        val root = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        assertEquals(BEFORE_CTL_915, sha256(withoutRequesters(withoutFamily(root)).toString()))
    }

    @Test
    fun thePantryLeavesTheBrainsPlayAsItWas() {
        // CTL-924: no brain cooks, buys pantry goods or gives gifts, so the new dishes, the pantry and the tastes change
        // nothing they do; the save differs only by the two new recipes in the `cooking` tunables and version 38:
        // without them it is byte for byte CTL-923's (BEFORE_CTL_924).
        val solo = Scenarios.named("solo")
        val state = World(solo.actors, seed = 1).apply { play(GameDate.DAYS_PER_YEAR) }.state
        assertTrue(state.players.none { (it.flowsSeason[MoneyFlow.PANTRY] ?: 0L) != 0L })
        val root = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        assertEquals(BEFORE_CTL_924, sha256(withoutPantry(root).toString()))
    }

    @Test
    fun theJewelerLeavesTheBrainsPlayAsItWas() {
        // CTL-928: no brain buys from the jeweler, holds a gold bar or a ruby, or gives a gift, so the play is unchanged;
        // the save differs only by the `festivalStalls` tunables' `jewelerPercent`, the junkshop's two new goods and
        // version 40: without them it is byte for byte CTL-927's (BEFORE_CTL_928).
        val solo = Scenarios.named("solo")
        val state = World(solo.actors, seed = 1).apply { play(GameDate.DAYS_PER_YEAR) }.state
        assertTrue(state.players.none { it.inventory.count(ItemIds.GOLD_BAR) + it.inventory.count(ItemIds.RUBY) > 0 })
        val root = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        assertEquals(BEFORE_CTL_928, sha256(withoutJeweler(root).toString()))
    }

    @Test
    fun theRoastPigLeavesTheBrainsPlayAsItWas() {
        // CTL-930: no brain cooks, so nobody roasts, holds or sells a whole roast pig and the play is unchanged; the save
        // differs only by the roast pig's recipe, each recipe's `maxBatches`, `minutes` and `stamina` (null) and version
        // 41: without them it is byte for byte CTL-929's (BEFORE_CTL_930).
        val solo = Scenarios.named("solo")
        val state = World(solo.actors, seed = 1).apply { play(GameDate.DAYS_PER_YEAR) }.state
        assertTrue(state.players.none { it.inventory.count(ItemIds.WHOLE_ROAST_PIG) > 0 })
        val root = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        assertEquals(BEFORE_CTL_930, sha256(withoutRoastPig(root).toString()))
    }

    /**
     * [root] (a save) as version 40 wrote it: no whole roast pig in the cooking recipes, and no `maxBatches`, `minutes`
     * or `stamina` in a recipe (CTL-930). withoutJeweler starts from it.
     */
    private fun withoutRoastPig(root: JsonObject): JsonObject {
        val state = withoutTownProjects(root).getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val cooking = tunables.getValue("cooking").jsonObject
        val recipes = JsonObject(
            (cooking.getValue("recipes").jsonObject - ItemIds.WHOLE_ROAST_PIG).mapValues { (_, recipe) ->
                JsonObject(recipe.jsonObject - setOf("maxBatches", "minutes", "stamina"))
            },
        )
        val cookingBefore = JsonObject(cooking + ("recipes" to recipes))
        val before = JsonObject(state + ("tunables" to JsonObject(tunables + ("cooking" to cookingBefore))))
        return JsonObject(root + ("version" to JsonPrimitive(40)) + ("state" to before))
    }

    /**
     * [root] (a save) as version 39 wrote it: no `jewelerPercent` in the `festivalStalls` tunables, and the `mining`
     * tunables' junkshop lists without the gold bar and the ruby (CTL-928). withoutFestivalStalls starts from it.
     */
    private fun withoutJeweler(root: JsonObject): JsonObject {
        val state = withoutRoastPig(root).getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val stalls = JsonObject(tunables.getValue("festivalStalls").jsonObject - "jewelerPercent")
        val newGoods = setOf(ItemIds.GOLD_BAR, ItemIds.RUBY)
        val mining = listOf("junkshopBuys", "junkshopReducedGoods").fold(tunables.getValue("mining").jsonObject) {
                m,
                key,
            ->
            JsonObject(
                m + (
                    key to JsonArray(
                        m.getValue(key).jsonArray.filter {
                            it.jsonPrimitive.content !in newGoods
                        },
                    )
                    ),
            )
        }
        val before =
            JsonObject(
                state + ("tunables" to JsonObject(tunables + ("festivalStalls" to stalls) + ("mining" to mining))),
            )
        return JsonObject(root + ("version" to JsonPrimitive(39)) + ("state" to before))
    }

    @Test
    fun festivalStallsLeaveTheBrainsPlayAsItWas() {
        // CTL-926: no brain rents a festival stall, so nothing sells there and the play is unchanged; the save differs
        // only by the `festivalStalls` tunables, the empty `festivalStalls`, the night's `festivalSales` and each
        // stall sale's `festival` (false) and version 39: without them it is byte for byte CTL-925's (BEFORE_CTL_926).
        val solo = Scenarios.named("solo")
        val state = World(solo.actors, seed = 1).apply { play(GameDate.DAYS_PER_YEAR) }.state
        assertTrue(state.players.none { (it.flowsSeason[MoneyFlow.FESTIVAL_STALL_RENT] ?: 0L) != 0L })
        assertTrue(state.lastNight!!.players.all { it.festivalSales.isEmpty() })
        val root = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        assertEquals(BEFORE_CTL_926, sha256(withoutFestivalStalls(root).toString()))
    }

    /**
     * [root] (a save) as version 38 wrote it: no `festivalStalls` in the state or the tunables, no `festivalSales` in
     * the night summary's players and no `festival` in their stall sales (CTL-926). withoutPantry starts from it; it
     * starts from withoutJeweler (CTL-928).
     */
    private fun withoutFestivalStalls(root: JsonObject): JsonObject {
        val state = withoutJeweler(root).getValue("state").jsonObject
        val tunables = JsonObject(state.getValue("tunables").jsonObject - "festivalStalls")
        val night = state["lastNight"] as? JsonObject
        val lastNight = night?.let {
            val players = JsonArray(
                it.getValue("players").jsonArray.map { player ->
                    val p = player.jsonObject
                    val sales =
                        JsonArray(
                            p.getValue("sales").jsonArray.map { sale ->
                                JsonObject(sale.jsonObject - "festival")
                            },
                        )
                    JsonObject(p - "festivalSales" + ("sales" to sales))
                },
            )
            JsonObject(it + ("players" to players))
        }
        val before = JsonObject(
            state - "festivalStalls" + ("tunables" to tunables) +
                (lastNight?.let { mapOf("lastNight" to it) }.orEmpty()),
        )
        return JsonObject(root + ("version" to JsonPrimitive(38)) + ("state" to before))
    }

    /**
     * [root] (a save) as version 37 wrote it: the `cooking` tunables' recipes without the sweet rice cake and the seafood
     * platter (CTL-924). withoutSchool and withoutFamily, the strip chains' first steps, start from it since then; it
     * starts from withoutFestivalStalls (CTL-926).
     */
    private fun withoutPantry(root: JsonObject): JsonObject {
        val state = withoutFestivalStalls(root).getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val cooking = tunables.getValue("cooking").jsonObject
        val recipes = JsonObject(cooking.getValue("recipes").jsonObject - CookingTunables.PANTRY_RECIPES.keys)
        val before =
            JsonObject(
                state + (
                    "tunables" to JsonObject(
                        tunables + ("cooking" to JsonObject(cooking + ("recipes" to recipes))),
                    )
                    ),
            )
        return JsonObject(root + ("version" to JsonPrimitive(37)) + ("state" to before))
    }

    @Test
    fun schoolLeavesTheBrainsPlayAsItWas() {
        // CTL-918: no brain has children, so nobody goes to school, is taught or does a teen's chore; the save differs
        // only by the school's numbers in the `family` tunables and version 37: without them it is CTL-915's
        // (BEFORE_CTL_918).
        val solo = Scenarios.named("solo")
        val state = World(solo.actors, seed = 1).apply { play(GameDate.DAYS_PER_YEAR) }.state
        assertTrue(state.players.all { it.family == Family() })
        val root = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        assertEquals(BEFORE_CTL_918, sha256(withoutRequesters(withoutSchool(root)).toString()))
    }

    /** [root] (a save) as version 36 wrote it: no school numbers in the `family` tunables (CTL-918). */
    private fun withoutSchool(root: JsonObject): JsonObject {
        val state = withoutPantry(root).getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val school = setOf("schoolFeePesos", "schoolStartHour", "schoolEndHour", "schoolXp", "teachXp", "teachMinutes")
        val family = JsonObject(tunables.getValue("family").jsonObject - school)
        val before = JsonObject(state + ("tunables" to JsonObject(tunables + ("family" to family))))
        return JsonObject(root + ("version" to JsonPrimitive(36)) + ("state" to before))
    }

    /** [root] (a save) as version 35 wrote it: no `family` in the tunables or in any player, and no `childArrived` or `cribBoxed` in the night summary (CTL-915). */
    private fun withoutFamily(root: JsonObject): JsonObject {
        val state = withoutPantry(root).getValue("state").jsonObject
        val tunables = JsonObject(state.getValue("tunables").jsonObject - "family")
        val players = JsonArray(state.getValue("players").jsonArray.map { JsonObject(it.jsonObject - "family") })
        val lastNight = (state["lastNight"] as? JsonObject)?.let { night ->
            val nightPlayers = night["players"]?.jsonArray?.map {
                JsonObject(it.jsonObject - "childArrived" - "cribBoxed")
            }
            if (nightPlayers == null) night else JsonObject(night + ("players" to JsonArray(nightPlayers)))
        }
        val before = JsonObject(
            state + ("tunables" to tunables) + ("players" to players) +
                listOfNotNull(lastNight?.let { "lastNight" to it }),
        )
        return JsonObject(root + ("version" to JsonPrimitive(35)) + ("state" to before))
    }

    @Test
    fun petsLeaveTheBrainsPlayAsItWas() {
        // CTL-907: no brain adopts, cares for or buys for a pet; the bots' actors are humans, so each is offered the
        // stray on its third play day and leaves it waiting. Without `pets` in the tunables, each player's `pet`,
        // `strayOffer` and `strayAnswered` and save version 35 the save is byte for byte CTL-905's (BEFORE_CTL_907).
        val solo = Scenarios.named("solo")
        val state = World(solo.actors, seed = 1).apply { play(GameDate.DAYS_PER_YEAR) }.state
        assertTrue(state.players.all { it.pet == null && !it.strayAnswered && it.morning == null })
        assertTrue(state.players.filter { it.human }.all { it.strayOffer != null })
        val root = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        assertEquals(BEFORE_CTL_907, sha256(withoutRequesters(withoutPets(root)).toString()))
    }

    /**
     * [root] (a save) as version 34 wrote it: no players' `pet`, `strayOffer` or `strayAnswered`, no `pets` tunables
     * (CTL-907). Nobody keeps a pet in the bots' worlds, so no morning holds a `petFind`.
     */
    private fun withoutPets(root: JsonObject): JsonObject {
        val state = withoutFamily(root).getValue("state").jsonObject
        val tunables = JsonObject(state.getValue("tunables").jsonObject - "pets")
        val players = JsonArray(
            state.getValue("players").jsonArray.map {
                JsonObject(it.jsonObject - "pet" - "strayOffer" - "strayAnswered")
            },
        )
        val before = JsonObject(state + ("tunables" to tunables) + ("players" to players))
        return JsonObject(root + ("version" to JsonPrimitive(34)) + ("state" to before))
    }

    /**
     * [root] (a save) as version 33 wrote it: no players' `morning`, no `choreHour` in the `relationships` tunables
     * (CTL-905). Nobody is married in the bots' worlds, so no `spouse` holds chore fields. CTL-907's fields left out
     * first.
     */
    private fun withoutChores(root: JsonObject): JsonObject {
        val state = withoutPets(root).getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val relationships = JsonObject(tunables.getValue("relationships").jsonObject - "choreHour")
        val players = JsonArray(state.getValue("players").jsonArray.map { JsonObject(it.jsonObject - "morning") })
        val before = JsonObject(
            state + ("tunables" to JsonObject(tunables + ("relationships" to relationships))) + ("players" to players),
        )
        return JsonObject(root + ("version" to JsonPrimitive(33)) + ("state" to before))
    }

    /**
     * [root] (a save) as version 32 wrote it: no players' `spouse`, no friendships' `married`, no `spouseMovedIn` in
     * the last night's players, no wedding numbers in the `relationships` tunables (CTL-902); CTL-905's fields left out
     * first.
     */
    private fun withoutWedding(root: JsonObject): JsonObject {
        val state = withoutChores(root).getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val weddingKeys = setOf(
            "weddingLeadDays",
            "weddingStartHour",
            "weddingEndHour",
            "weddingMinutes",
            "simpleWeddingReputation",
            "fineWeddingReputation",
            "simpleWeddingGuests",
            "fineWeddingGuests",
            "fineWeddingDemandPercent",
            "weddingMissedDays",
        )
        val relationships = JsonObject(tunables.getValue("relationships").jsonObject.filterKeys { it !in weddingKeys })
        val players = JsonArray(
            state.getValue("players").jsonArray.map { player ->
                val p = player.jsonObject
                val friendship = p["friendship"]?.jsonObject?.let { all ->
                    JsonObject(all.mapValues { (_, f) -> JsonObject(f.jsonObject - "married") })
                }
                JsonObject((p - "spouse") + listOfNotNull(friendship?.let { "friendship" to it }))
            },
        )
        val lastNight = (state["lastNight"] as? JsonObject)?.let { night ->
            val nightPlayers = night["players"]?.jsonArray?.map { JsonObject(it.jsonObject - "spouseMovedIn") }
            JsonObject(night + listOfNotNull(nightPlayers?.let { "players" to JsonArray(it) }))
        }
        val before = JsonObject(
            state + ("tunables" to JsonObject(tunables + ("relationships" to relationships))) + ("players" to players) +
                listOfNotNull(lastNight?.let { "lastNight" to it }),
        )
        return JsonObject(root + ("version" to JsonPrimitive(32)) + ("state" to before))
    }

    /**
     * [root] (a save) as version 31 wrote it: no players' `engaged` or `bandsOrder`, no ring numbers in the
     * `relationships` tunables (CTL-901); CTL-902's fields left out first.
     */
    private fun withoutRings(root: JsonObject): JsonObject {
        val state = withoutWedding(root).getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val ringKeys = setOf(
            "proposeHearts",
            "simpleRingPesos",
            "fineRingPesos",
            "ringMiningLevel",
            "ringMakePesos",
            "ringMakeMinutes",
            "bandsMakePesos",
            "bandsOrderPesos",
        )
        val relationships = JsonObject(tunables.getValue("relationships").jsonObject.filterKeys { it !in ringKeys })
        val players = JsonArray(
            state.getValue("players").jsonArray.map { JsonObject(it.jsonObject - "engaged" - "bandsOrder") },
        )
        val before = JsonObject(
            state + ("tunables" to JsonObject(tunables + ("relationships" to relationships))) + ("players" to players),
        )
        return JsonObject(root + ("version" to JsonPrimitive(31)) + ("state" to before))
    }

    /**
     * [root] (a save) as version 30 wrote it: no players' `partner`, only the heart events' numbers in the
     * `relationships` tunables (CTL-899); CTL-901's fields left out first.
     */
    private fun withoutDating(root: JsonObject): JsonObject {
        val state = withoutRings(root).getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val heartEventKeys = setOf("heartEventHearts", "heartEventMinutes", "heartEventPoints", "goodReplyPoints")
        val relationships =
            JsonObject(tunables.getValue("relationships").jsonObject.filterKeys { it in heartEventKeys })
        val players = JsonArray(state.getValue("players").jsonArray.map { JsonObject(it.jsonObject - "partner") })
        val before = JsonObject(
            state + ("tunables" to JsonObject(tunables + ("relationships" to relationships))) + ("players" to players),
        )
        return JsonObject(root + ("version" to JsonPrimitive(30)) + ("state" to before))
    }

    /**
     * [root] (a save) with each request's `requester` left out (CTL-897): the only thing the six romance candidates
     * changed in a world the brains play. The "leave the play as it was" pins from before CTL-897 are re-taken on
     * CTL-896's develop with this applied (each test's own fields still left out as before).
     */
    private fun withoutRequesters(root: JsonObject): JsonObject {
        val state = root.getValue("state").jsonObject
        val requests = JsonArray(state.getValue("requests").jsonArray.map { JsonObject(it.jsonObject - "requester") })
        return JsonObject(root + ("state" to JsonObject(state + ("requests" to requests))))
    }

    @Test
    fun requestsLeaveTheBrainsPlayAsItWas() {
        // CTL-865: the solo actors are humans, so villagers post requests every morning, but no brain takes one and
        // they roll on their own stream: without the requests, their tunables and save version 23 the save is byte
        // for byte CTL-884's.
        val save = SaveCodec.encode(
            soloYear(),
        )
        val root = Json.parseToJsonElement(save).jsonObject
        val state = root.getValue("state").jsonObject
        assertTrue(state.getValue("requests").jsonArray.isNotEmpty())
        assertEquals(BEFORE_CTL_865, sha256(withoutRequests(root).toString()))
    }

    @Test
    fun todaysGoalsLeaveTheBrainsPlayAsItWas() {
        // CTL-880: the solo actors are humans, so Today's goals are rolled and counted for them, but only the world
        // screen claims them and they roll on their own stream: without them, their tunables and save version 24 the
        // save is byte for byte CTL-866's (BEFORE_CTL_880).
        val save = SaveCodec.encode(
            soloYear(),
        )
        val root = Json.parseToJsonElement(save).jsonObject
        val players = root.getValue("state").jsonObject.getValue("players").jsonArray
        assertTrue(players.any { it.jsonObject["daily"] != JsonNull })
        assertEquals(BEFORE_CTL_880, sha256(withoutDailyGoals(withoutRequesters(root)).toString()))
    }

    @Test
    fun contestsLeaveTheBrainsPlayAsItWas() {
        // CTL-867: the solo actors are humans and festivals come round, but no brain enters a contest, so none is
        // judged and nobody is paid: without the contest entries, ribbons, tunables and save version 25 the save is
        // byte for byte CTL-880's (BEFORE_CTL_867).
        val save = SaveCodec.encode(
            soloYear(),
        )
        val root = Json.parseToJsonElement(save).jsonObject
        val players = root.getValue("state").jsonObject.getValue("players").jsonArray
        assertTrue(players.all { it.jsonObject.getValue("ribbons").jsonArray.isEmpty() })
        assertEquals(BEFORE_CTL_867, sha256(withoutContests(withoutRequesters(root)).toString()))
    }

    @Test
    fun festivalFoodLeavesTheBrainsPlayAsItWas() {
        // CTL-889: no brain buys or eats a snack, so nobody is Refreshed and every action costs what it did; without
        // the `festivalFood` tunables, each player's `boost` (null) and save version 28 the save is byte for byte
        // CTL-888's (BEFORE_CTL_889).
        val save = SaveCodec.encode(
            soloYear(),
        )
        val root = Json.parseToJsonElement(save).jsonObject
        val players = root.getValue("state").jsonObject.getValue("players").jsonArray
        assertTrue(players.all { it.jsonObject.getValue("boost") is JsonNull })
        assertEquals(BEFORE_CTL_889, sha256(withoutFestivalFood(withoutRequesters(root)).toString()))
    }

    /**
     * Solo, seed 1, after day 112's night. [fixes] false: fix requests switched off (CTL-891), so the board holds the
     * BRINGs the worlds before it did and the pins before CTL-891 still read; [withoutFixRequests] strips what's left.
     */
    private fun soloYear(fixes: Boolean = false): GameState {
        val off = Balance.DEFAULT.requests.copy(fixChancePercent = 0, fixAfterLandfallMin = 0, fixAfterLandfallMax = 0)
        val tunables = if (fixes) Balance.DEFAULT else Balance.DEFAULT.copy(requests = off)
        return World(Scenarios.named("solo").actors, seed = 1, tunables).apply { play(GameDate.DAYS_PER_YEAR) }.state
    }

    @Test
    fun fixRequestsLeaveTheBrainsPlayAsItWas() {
        // CTL-891: the solo actors are humans, so villagers post fix requests too, but no brain takes one and they roll
        // on the request stream: every player and the rest of the world are as with fixes off; only the board (fixes
        // take room from BRINGs), its ids and Today's goals (a request goal fits a board with one on it) differ.
        val on = soloYear(fixes = true)
        val off = soloYear(fixes = false)
        assertEquals(off.players.map { it.copy(daily = null) }, on.players.map { it.copy(daily = null) })
        fun GameState.rest() =
            copy(players = emptyList(), requests = emptyList(), nextRequestId = 0, tunables = Balance.DEFAULT)
        assertEquals(off.rest(), on.rest())
        assertTrue(on.nextRequestId != off.nextRequestId || on.requests != off.requests, "fixes were posted")
        // With fixes off and their fields left out, the save is byte for byte CTL-890's (BEFORE_CTL_891).
        val root = Json.parseToJsonElement(SaveCodec.encode(off)).jsonObject
        assertEquals(BEFORE_CTL_891, sha256(withoutFixRequests(withoutRequesters(root)).toString()))
    }

    @Test
    fun heartEventsLeaveTheBrainsPlayAsItWas() {
        // CTL-894: no brain plays a heart event, so without the `relationships` tunables, each player's `heartEventOn`,
        // each friendship's `heartEventsSeen` and save version 30 the save is byte for byte CTL-891's (BEFORE_CTL_894).
        val solo = Scenarios.named("solo")
        val state = World(solo.actors, seed = 1).apply { play(GameDate.DAYS_PER_YEAR) }.state
        assertTrue(
            state.players.all { p ->
                p.heartEventOn == null &&
                    p.friendship.values.all { it.heartEventsSeen.isEmpty() }
            },
        )
        val root = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        assertEquals(BEFORE_CTL_894, sha256(withoutHeartEvents(withoutRequesters(root)).toString()))
    }

    /**
     * [root] (a save) as version 29 wrote it: no `relationships` tunables, no players' `heartEventOn`, no friendships'
     * `heartEventsSeen` (CTL-894).
     */
    private fun withoutHeartEvents(root: JsonObject): JsonObject {
        val state = withoutDating(root).getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val players = JsonArray(
            state.getValue("players").jsonArray.map { player ->
                val p = player.jsonObject
                val friendship = p["friendship"]?.jsonObject?.mapValues { (_, f) ->
                    JsonObject(f.jsonObject - "heartEventsSeen")
                }
                JsonObject(
                    p - "heartEventOn" +
                        (if (friendship != null) mapOf("friendship" to JsonObject(friendship)) else emptyMap()),
                )
            },
        )
        val before = JsonObject(state + ("tunables" to JsonObject(tunables - "relationships")) + ("players" to players))
        return JsonObject(root + ("version" to JsonPrimitive(29)) + ("state" to before))
    }

    /**
     * [root] (a save) as version 28 wrote it: no requests' `place` or `storm`, no fix numbers in the request tunables
     * (CTL-891).
     */
    private fun withoutFixRequests(root: JsonObject): JsonObject {
        val state = withoutHeartEvents(root).getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val requestTunables = JsonObject(tunables.getValue("requests").jsonObject.filterKeys { !it.startsWith("fix") })
        val requests =
            JsonArray(state.getValue("requests").jsonArray.map { JsonObject(it.jsonObject - "place" - "storm") })
        val before = JsonObject(
            state + ("requests" to requests) + ("tunables" to JsonObject(tunables + ("requests" to requestTunables))),
        )
        return JsonObject(root + ("version" to JsonPrimitive(28)) + ("state" to before))
    }

    /** [root] (a save) as version 27 wrote it: no `festivalFood` tunables, no players' `boost` (CTL-889), no fixes. */
    private fun withoutFestivalFood(root: JsonObject): JsonObject {
        val state = withoutFixRequests(root).getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val players = JsonArray(state.getValue("players").jsonArray.map { JsonObject(it.jsonObject - "boost") })
        val before = JsonObject(state + ("tunables" to JsonObject(tunables - "festivalFood")) + ("players" to players))
        return JsonObject(root + ("version" to JsonPrimitive(27)) + ("state" to before))
    }

    @Test
    fun storageLeavesTheBrainsPlayAsItWas() {
        // CTL-888: no brain stores anything, so without the `storage` tunables, each player's empty `storage` and save
        // version 27 the save is byte for byte CTL-886's (BEFORE_CTL_888).
        val save = SaveCodec.encode(
            soloYear(),
        )
        val root = Json.parseToJsonElement(save).jsonObject
        assertEquals(BEFORE_CTL_888, sha256(withoutStorage(withoutRequesters(root)).toString()))
    }

    /** [root] (a save) as version 26 wrote it: no `storage` tunables, no players' `storage` (CTL-888), no carts. */
    private fun withoutStorage(root: JsonObject): JsonObject {
        val state = withoutFestivalFood(root).getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val players = JsonArray(state.getValue("players").jsonArray.map { JsonObject(it.jsonObject - "storage") })
        val before = JsonObject(state + ("tunables" to JsonObject(tunables - "storage")) + ("players" to players))
        return JsonObject(root + ("version" to JsonPrimitive(26)) + ("state" to before))
    }

    @Test
    fun cookingLeavesTheBrainsPlayAsItWas() {
        // CTL-886: no brain cooks (nor has a recipe to reach for), so without the `cooking` tunables and save version
        // 26 the save is byte for byte CTL-867's (BEFORE_CTL_886).
        val save = SaveCodec.encode(
            soloYear(),
        )
        val root = Json.parseToJsonElement(save).jsonObject
        assertEquals(BEFORE_CTL_886, sha256(withoutCooking(withoutRequesters(root)).toString()))
    }

    /** [root] (a save) as version 25 wrote it: no `cooking` tunables (CTL-886), nor storage. */
    private fun withoutCooking(root: JsonObject): JsonObject {
        val state = withoutStorage(root).getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val before = JsonObject(state + ("tunables" to JsonObject(tunables - "cooking")))
        return JsonObject(root + ("version" to JsonPrimitive(25)) + ("state" to before))
    }

    /**
     * [root] (a save) as version 24 wrote it: no `contestEntries`, no players' `ribbons`, no `contest` tunables nor
     * last night's `contest` (CTL-867), nor cooking.
     */
    private fun withoutContests(root: JsonObject): JsonObject {
        val state = withoutCooking(root).getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val players = JsonArray(state.getValue("players").jsonArray.map { JsonObject(it.jsonObject - "ribbons") })
        val lastNight = state["lastNight"]?.let { if (it is JsonObject) JsonObject(it - "contest") else it }
        val before = JsonObject(
            state - "contestEntries" + ("players" to players) + ("tunables" to JsonObject(tunables - "contest")) +
                (if (lastNight != null) mapOf("lastNight" to lastNight) else emptyMap()),
        )
        return JsonObject(root + ("version" to JsonPrimitive(24)) + ("state" to before))
    }

    /** [root] (a save) as version 23 wrote it: no players' `daily`, no `daily` tunables (CTL-880), nor contests. */
    private fun withoutDailyGoals(root: JsonObject): JsonObject {
        val state = withoutContests(root).getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val players = JsonArray(state.getValue("players").jsonArray.map { JsonObject(it.jsonObject - "daily") })
        val before = JsonObject(state + ("players" to players) + ("tunables" to JsonObject(tunables - "daily")))
        return JsonObject(root + ("version" to JsonPrimitive(23)) + ("state" to before))
    }

    /** [root] (a save) as version 22 wrote it: no requests, no request tunables (CTL-865), nor Today's goals. */
    private fun withoutRequests(root: JsonObject): JsonObject {
        val state = withoutDailyGoals(root).getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val before =
            JsonObject(state - "requests" - "nextRequestId" + ("tunables" to JsonObject(tunables - "requests")))
        return JsonObject(root + ("version" to JsonPrimitive(22)) + ("state" to before))
    }

    @Test
    fun theVendorsAfternoonRunOffPlaysTheWorldAsBefore() {
        // CTL-883: off by default, so solo plays exactly as before it; only the new tunable is in the save. Without it
        // the save is byte for byte CTL-882's (the pin before this ticket).
        assertFalse(Balance.DEFAULT.boardBrains.vendorAfternoonBoard)
        val save = SaveCodec.encode(
            soloYear(),
        )
        val root = Json.parseToJsonElement(save).jsonObject
        val state = root.getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val withoutIt = JsonObject(state + ("tunables" to JsonObject(tunables - "boardBrains")))
        val before = JsonObject(root + ("state" to withoutIt))
        assertEquals(BEFORE_CTL_883, sha256(withoutRequests(before).toString()))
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
    fun eventsAllSchedulesEveryKindOnceAndNothingElse() {
        val scenario = Scenarios.named("events-all")
        assertEquals(EconomyEventKind.entries.toSet(), scenario.events.map { it.kind }.toSet())
        assertEquals(EconomyEventKind.entries.size, scenario.events.size)
        val tunables = Balance.DEFAULT.withOverrides(scenario.overrides)
        val world = World(scenario.actors, seed = 1, tunables, events = scenario.events)
        assertEquals(scenario.events.map { it.event(tunables) }, world.state.economyEvents)
        // Off: the world rolls none of its own, so after a year only the scenario's are there.
        world.play(GameDate.DAYS_PER_YEAR)
        assertEquals(scenario.events.map { it.event(tunables) }, world.state.economyEvents)
        val drought = world.state.economyEvents.single { it.kind == EconomyEventKind.DROUGHT }
        assertEquals(drought.startDay - 7, drought.announcedOn) // a drought's notice
        assertEquals(tunables.eventDays[EconomyEventKind.DROUGHT], drought.days)
    }

    @Test
    fun badEventsFailNamingTheField() {
        fun error(events: String) = assertFailsWith<ScenarioException> {
            Scenarios.parse("bad.json", scenario(extra = """"events": [ $events ],"""))
        }.message.orEmpty()
        val noItem = error("""{ "kind": "ANIMAL_DISEASE", "day": 40 }""")
        assertTrue("events" in noItem && "ANIMAL_DISEASE" in noItem, noItem)
        val overlap =
            error("""{ "kind": "FUEL_HIKE", "day": 40 }, { "kind": "ANIMAL_DISEASE", "day": 45, "item": "pork" }""")
        assertTrue("running at once" in overlap, overlap)
        // A festival is a calendar effect, outside the one-at-a-time cap.
        Scenarios.parse(
            "bad.json",
            scenario(
                extra = """"events": [ { "kind": "FUEL_HIKE", "day": 40 }, { "kind": "FESTIVAL_BOOM", "day": 42 } ],""",
            ),
        )
        val early = error("""{ "kind": "FUEL_HIKE", "day": 0 }""")
        assertTrue("day below 1" in early, early)
    }

    @Test
    fun onlyAFarmerOrAWorkerMines() {
        val error = assertFailsWith<ScenarioException> {
            Scenarios.parse("bad.json", scenario(actor = """{ "kind": "HUMAN", "role": "VENDOR", "miner": true }"""))
        }
        assertTrue("miner" in error.message.orEmpty(), error.message)
        val worker = Scenarios.parse(
            "bad.json",
            scenario(actor = """{ "kind": "HUMAN", "role": "WORKER", "miner": true }"""),
        )
        assertTrue(worker.actors.single().miner)
    }

    @Test
    fun minersRecordTheirTripsHoursAndMoney() {
        val run = runWorld(Scenarios.named("miner-worker"), seeds = 1, years = 1).single()
        val rows = run.recorder.actors.records()
        val miners = rows.filter { it["miner"] == "1" }
        assertEquals(setOf("p1", "p2"), miners.map { it.getValue("actor") }.toSet())
        // The road opens on day 29: nothing in the first season, trips and mining hours after it.
        assertTrue(miners.filter { it["season"] == "DRY" }.all { it.num("mining_trips") == 0.0 })
        val later = miners.filter { it["season"] != "DRY" }
        assertTrue(later.sumOf { it.num("mining_trips") } > 100, "$later")
        assertTrue(later.sumOf { it.num("mining_hours") } > 0 && later.sumOf { it.num("mining_income") } > 0)
        assertTrue(rows.filter { it["miner"] == "0" }.all { it.num("mining_trips") == 0.0 })
        run.world.seats.forEach { assertEquals(emptyList(), it.bot.rejections, it.playerId) }
    }

    @Test
    fun anInjuryLosesItsDayAndTheDaysWithoutATripAfterIt() {
        val lost = LostMiningDays()
        // (trips, injuries) a day: mining, an injury, a day off, another off, mining again, a day off.
        val days = listOf(1 to 0, 1 to 1, 0 to 0, 0 to 0, 1 to 0, 0 to 0)
        assertEquals(listOf(0, 1, 1, 1, 0, 0), days.map { (trips, injuries) -> lost.day(trips, injuries) })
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
        assertTrue("npcFloorPercent" in message, message)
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

    @Test
    fun aWhatIfOnANestedNumberChangesTheRun() {
        // CTL-609: the livestock numbers are nested; `--set livestock.chickPrice=...` still reaches the butcher.
        val command = WorldCommand.parse(listOf("world", "solo", "--set", "livestock.chickPrice=600"))
        assertEquals(mapOf("livestock.chickPrice" to JsonPrimitive(600)), command.overrides)
        val butcherCash = { overrides: Map<String, JsonElement> ->
            val run = runWorld(Scenarios.named("solo"), seeds = 1, years = 1, overrides = overrides).single()
            run.world.state.players.single { it.role == Role.BUTCHER }.let { it.cash + it.savings }
        }
        val dear = butcherCash(command.overrides)
        assertTrue(dear != butcherCash(emptyMap()), "chicks at P600 changed nothing")
        assertEquals(600, Balance.DEFAULT.withOverrides(command.overrides).livestock.chickPrice)
    }

    private fun scenario(actor: String = """{ "kind": "HUMAN", "role": "FARMER" }""", extra: String = "") =
        """{ "name": "bad", "years": 1, "seeds": 1, $extra "actors": [ $actor ] }"""

    private fun sha256(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

    // CTL-951: save version 51, the photo contest's and the Daily's state, the night's photoContest and readerPhoto
    // and the new photo numbers; no brain enters or sends a photo, so the play is unchanged
    // (thePhotoContestLeavesTheBrainsPlayAsItWas: without them the save hashes to CTL-950's, BEFORE_CTL_951).

    private companion object {
        // CTL-408: the marketplace board, its trades and save version 7 moved it. CTL-410: only the two new board
        // price tunables in the save (without them the save is byte for byte the CTL-408 one). CTL-411: the animal
        // disease runs 7 days (eventDays in the save) and the butcher posts meat its stall can't show on the board.
        // CTL-412: stallIdleDays in the save, and the butcher gives its stall up on the nights it would stand empty.
        // CTL-501: vendors post buy orders that farmers fill, butchers no longer post (butcherPostsSellOrders in the
        // save), and the display costs ₱1,200. CTL-507: the healer tunables in the save, the butcher's 2 starting hens.
        // CTL-509: the butcher takes its stall only when what it shows pays the rent.
        // CTL-511: supply contracts (the contracts and their tunables in the save; vendors offer, farmers grow).
        // CTL-513: contractMinPartKg in the save; farmers sign parts, lease plots for contracts, decline what the next
        // season can't pay for.
        // CTL-516: vendors offer only what a farmer grows well in each season the contract runs in, shorten or skip
        // the rest, and keep a slot free while an open offer can be split.
        // CTL-517: worldSeed in the save; economy events roll from it and the season.
        // CTL-518: vendorContractSharePercent and brainContractTopUpPercent in the save; vendors offer more.
        // CTL-604: stall haggling (the haggling tunables and the day's haggles in the save); STOCK_STALL XP 8.
        // CTL-606: only the eating tunables and each player's mealsToday in the save (without them the save is byte
        // for byte the CTL-604 one; brains don't eat).
        // CTL-607: only each player's tally and goalGiftClaimed in the save (without them the save is byte for byte
        // the CTL-606 one; brains never claim the gift).
        // CTL-609: only the save's layout (version 9, the livestock numbers nested, the goals' numbers in the tunables);
        // the world runs' CSVs are byte for byte the CTL-607 ones.
        // CTL-611: board orders sized by the vendors' best day of the week, a farmer's covering until its next
        // harvest; vendors' crop buy orders only while a farmer can fill them (brains only, no save change).
        // CTL-701: fish in the village demand and the household budget (₱600), the fishing tunables, each player's
        // fishing gear and the world's projects in the save (version 10); the neighbor vendor resells fish.
        // CTL-702: the solo world's fifth seat is a fisher neighbor (the stand-in farmer before); fishKgPercent 400.
        // CTL-802: fishKgPercent 110, so the world (and this hash) moves.
        // CTL-703: only the save's layout (version 11: the mining tunables, MINE XP, each player's mining gear and the
        // Village Fund); nobody mines, and the ledger CSVs are the CTL-702 ones plus three zero columns.
        // CTL-704: only mineKgPercent (2,350) in the save's mining tunables; nobody mines in solo.
        // CTL-708: only the save's layout (version 12: the fisher's goals in the goal table, each player's fish tally);
        // brains never claim the gift, and the solo world's CSVs are byte for byte the CTL-704 ones.
        // CTL-803: only the mining tunables in the save (clay, silver ore, quartz and amethyst get buyers, the
        // junkshop's 60%); nobody mines in solo, so the world's CSVs are the CTL-802 ones.
        // CTL-804: only the mining tunables in the save again (backpackPrice, 800); no brain buys the backpack.
        // CTL-807: the butcher now offers feed corn contracts outside the dry season (the lead capped at 28 nights),
        // so the solo world's contracts move; the watcher's new corn columns only read (without the brain change
        // the pin above held).
        // CTL-812: only the save's tunables (loanRepaidCreditBonus, 1); no solo actor is GREEDY, the one style that
        // borrows, so no loan or credit score moves.
        // CTL-813: hens no longer lay on a super typhoon day (PO, 2026-12-05), so the solo butcher's eggs after
        // year 1's super typhoon move, and with them its sales and the world's state.
        // CTL-819: only the save: version 13 and yesterday's wholesale middles. Without them (the field dropped,
        // version 12) the save hashes to CTL-813's 53cf1dca…edadeb, so no play changed.
        // CTL-821: the doc's festival days (two a season, by name) instead of 14 and 28, and paydays (15, 28) at 130%
        // demand: every season's stall sales move. Save version 14 drops festivalDays.
        // CTL-830: shifts +34%, pens for 4 pigs, the butcher's FEED and BUTCHER XP 5 and 40: the worker's wages and
        // the butcher's herd, sales and Livestock XP move.
        // CTL-832: PLANT, WATER, HARVEST 8 XP and CATCH 10: the farmer's and the fisher's levels come later.
        // CTL-833: from its first animal butchered, the butcher keeps fresh eggs for its pork days: its egg sales
        // (stall and wholesale) move after that.
        // CTL-838: only mineKgPercent (1,564) in the save's mining tunables; nobody mines in solo.
        // CTL-835: a rain night pays half the watering XP per rain-watered growing plot: Farming XP moves, and with
        // it the farmer's levels and what it unlocks.
        // CTL-836: only vendorGoodsPerDay (2, the vendor's goods a day as before) in the save's tunables.
        // CTL-839: only mineKgPercent (2,150) and the new deepFindPercent (38) in the save's mining tunables; nobody
        // mines in solo (its CSVs are byte-identical).
        // CTL-837: the new superEarlyHarvestMinGrowthPercent (25) in the save's tunables, and the farmer picks every
        // plot a quarter grown on a super typhoon warning (the engine's lower floor).
        // CTL-843: crop insurance: the new insurance tunables in the save, and the farmer buys a policy on the
        // Typhoon season's first day (premium out, a payout on each landfall night); priced by season (Rainy ₱180,
        // Typhoon ₱700) and none in the Rainy season (auto-PO on PR #239).
        // CTL-850: the weather and the storms roll from the world seed and the day (no longer the game's stream), so
        // seed 1 has other rain days and storms, and the game's stream is no longer advanced by the night's weather.
        // CTL-848: contract deliveries only of goods that keep another night; vendors offer and renew only for goods
        // listed last week and buy no reserve tonight's delivery covers; farmers sell what would spoil at a buyer
        // wholesale before filling buy orders.
        // CTL-851: the worker's perk 15 -> 19 (shift pay 446 at Labor 1).
        // CTL-825: the save keeps 7 days of wholesale middles (`middleHistory`) for `yesterdayMiddles`; no rule reads
        // them, so the play is unchanged, only the saved JSON.
        // CTL-826: the saved night summary's PlayerNight gains `contracts` (each contract's night, for the summary's
        // lines); the play is unchanged (the old hash holds with the field left out of the save).
        // CTL-828: save version 18, the `house` tunables and each player's `houseUpgrade2`; no brain buys upgrade 2,
        // so the play is unchanged (version 17 and those fields left out, the save hashes to the old f284dcb3…f805).
        // CTL-854: save version 19, the `furniture` tunables, each player's `furniture` (the starter bed and chest) and
        // the night summary's `furnitureBoxed`; no brain buys furniture, so the play is unchanged (version 18 and those
        // fields left out, the save hashes to the old 3b7446b6…12d4).
        // CTL-858: save version 20 and each player's `inbox` (the night's notices) and `noticesReadUpTo`; the play is
        // unchanged (version 19 and those fields left out, the save hashes to the old bbc1343a…083d).
        // CTL-859: the play moves: the brains' wish list goes on to house upgrade 2 and a furniture set (one piece a
        // day, kept in the box) through the purchase rule's reserve.
        // CTL-862: save version 21, the `friendship` tunables and each player's `friendship` and `reputation`; brains
        // never talk or give gifts, so the play is unchanged (version 20 and those fields left out, the save hashes to
        // the old a048dabb…d496).
        // CTL-881: the play moves: a kg of corn feeds like 2 kg (cornFeedPermille 2,000), so the neighbor butcher buys
        // corn (wholesale, the board, contracts) instead of feed; save version 22.
        // CTL-882: the play moves: a vendor's offer shortened to the season's end counts from the farmer's signing
        // day (tomorrow), and the fisher posts no fish a vendor can't fill (none: they spoil before the next fill).
        // CTL-883: boardBrains (vendorAfternoonBoard, off) in the save; the play is unchanged
        // (theVendorsAfternoonRunOffPlaysTheWorldAsBefore: without it the save hashes to CTL-882's).
        // CTL-884: the play moves: a want can draw on savings (the brain withdraws at the cooperative), so the solo
        // neighbors that save buy their house upgrades and furniture. Both pins move with it.
        // CTL-865: save version 23, the `requests` tunables and the villagers' `requests` (the solo actors are humans,
        // so they are posted); no brain takes one, so the play is unchanged (requestsLeaveTheBrainsPlayAsItWas: without
        // them the save hashes to CTL-884's, BEFORE_CTL_865).
        // CTL-880: save version 24, the `daily` tunables and each human player's Today goals (`daily`); only the
        // world screen claims them, so the play is unchanged (todaysGoalsLeaveTheBrainsPlayAsItWas: without them the
        // save hashes to CTL-866's, BEFORE_CTL_880).
        // CTL-867: save version 25, the `contest` tunables, `contestEntries` and each player's `ribbons`; no brain
        // enters a contest, so none is judged and the play is unchanged (contestsLeaveTheBrainsPlayAsItWas: without
        // them the save hashes to CTL-880's, BEFORE_CTL_867).
        // CTL-886: save version 26 and the `cooking` tunables; no brain cooks, so the play is unchanged
        // (cookingLeavesTheBrainsPlayAsItWas: without them the save hashes to CTL-867's, BEFORE_CTL_886).
        // CTL-888: save version 27, the `storage` tunables and each player's `storage`; no brain stores, so the play
        // is unchanged (storageLeavesTheBrainsPlayAsItWas: without them the save hashes to CTL-886's, BEFORE_CTL_888).
        // CTL-889: save version 28, the `festivalFood` tunables and each player's `boost`; no brain buys snacks, so the
        // play is unchanged (festivalFoodLeavesTheBrainsPlayAsItWas: without them the save hashes to CTL-888's,
        // BEFORE_CTL_889).
        // CTL-891: save version 29, fix requests (their tunables, each request's `place` and `storm`); they take room
        // on the board, so the solo world's requests and Today's goals move, but no brain takes one, so the play is
        // unchanged (fixRequestsLeaveTheBrainsPlayAsItWas: every player as with fixes off, and with fixes off and
        // their fields left out the save hashes to CTL-890's, BEFORE_CTL_891).
        // CTL-894: save version 30, the `relationships` tunables, each player's `heartEventOn` and each friendship's
        // `heartEventsSeen`; no brain plays a heart event, so the play is unchanged (heartEventsLeaveTheBrainsPlayAsItWas:
        // without them the save hashes to CTL-891's, BEFORE_CTL_894).
        // CTL-897: thirteen villagers present, so requests' requesters roll among thirteen; no brain takes a request,
        // so the play is unchanged (theRomanceCandidatesLeaveTheBrainsPlayAsItWas: without the requesters the save
        // hashes to CTL-896's, BEFORE_CTL_897). The older "as it was" pins below are without requesters since then.
        // CTL-899: save version 31, the dating numbers in the `relationships` tunables and each player's `partner`; no
        // brain dates, so the play is unchanged (datingLeavesTheBrainsPlayAsItWas: without them the save hashes to
        // CTL-898's, BEFORE_CTL_899). The older "as it was" pins strip them first since then.
        // CTL-901: save version 32, the ring numbers in the `relationships` tunables and each player's `engaged` and
        // `bandsOrder`; no brain buys a ring or proposes, so the play is unchanged (ringsLeaveTheBrainsPlayAsItWas:
        // without them the save hashes to CTL-900's, BEFORE_CTL_901). withoutDating strips them first since then.
        // CTL-902: save version 33, the wedding numbers in the `relationships` tunables, each player's `spouse` and the
        // night's `spouseMovedIn`; no brain marries, so the play is unchanged (weddingsLeaveTheBrainsPlayAsItWas: without
        // them the save hashes to CTL-901's, BEFORE_CTL_902). withoutRings strips them first since then.
        // CTL-905: save version 34, `choreHour` in the `relationships` tunables and each player's `morning`; no brain
        // marries, so no chore runs and the play is unchanged (choresLeaveTheBrainsPlayAsItWas: without them the save
        // hashes to CTL-904's, BEFORE_CTL_905). withoutWedding strips them first since then.
        // CTL-907: save version 35, `pets` in the tunables and each player's `pet`, `strayOffer` and `strayAnswered`; no
        // brain keeps a pet (each is offered the stray and leaves it), so the play is unchanged
        // (petsLeaveTheBrainsPlayAsItWas: without them the save hashes to CTL-905's, BEFORE_CTL_907). withoutChores
        // strips them first since then.
        // CTL-915: save version 36, `family` in the tunables and each player's `family`; no brain starts a family, so the
        // play is unchanged (familiesLeaveTheBrainsPlayAsItWas: without them the save hashes to CTL-907's,
        // BEFORE_CTL_915). withoutPets strips them first since then.
        // CTL-918: save version 37, the school's numbers in the `family` tunables; no brain has children, so the play is
        // unchanged (schoolLeavesTheBrainsPlayAsItWas: without them the save hashes to CTL-915's, BEFORE_CTL_918).
        // CTL-920: all twenty villagers present, so requests' requesters are rolled among twenty; no brain takes one,
        // so the play is unchanged (theLastSevenLeaveTheBrainsPlayAsItWas: without the requesters the save hashes to
        // CTL-919's, BEFORE_CTL_920). The pins from BEFORE_CTL_899 to BEFORE_CTL_918 are hashed with the requesters
        // left out since then (each recomputed on CTL-919's engine, develop at 353c865a).
        // CTL-924: save version 38, two more recipes in the `cooking` tunables; no brain cooks or buys pantry goods, so
        // the play is unchanged (thePantryLeavesTheBrainsPlayAsItWas: without them the save hashes to CTL-923's,
        // BEFORE_CTL_924). withoutSchool and withoutFamily strip them first since then.
        // CTL-926: save version 39, the `festivalStalls` tunables, the state's `festivalStalls`, the night's
        // `festivalSales` and each stall sale's `festival`; no brain rents a festival stall, so the play is unchanged
        // (festivalStallsLeaveTheBrainsPlayAsItWas: without them the save hashes to CTL-925's, BEFORE_CTL_926).
        // withoutPantry strips them first since then.
        // CTL-928: save version 40, `jewelerPercent` in the `festivalStalls` tunables, the gold bar and the ruby in the
        // junkshop's lists; no brain buys from the jeweler, so the play is unchanged (theJewelerLeavesTheBrainsPlayAsItWas:
        // without them the save hashes to CTL-927's, BEFORE_CTL_928). withoutFestivalStalls strips them first since then.
        // CTL-930: save version 41, the whole roast pig's recipe and each recipe's `maxBatches`, `minutes` and `stamina`;
        // no brain cooks, so the play is unchanged (theRoastPigLeavesTheBrainsPlayAsItWas: without them the save hashes
        // to CTL-929's, BEFORE_CTL_930). withoutJeweler strips them first since then.
        // CTL-934: save version 43 and the Fund book; it only writes down the fund's moves, so the play is unchanged
        // (theFundBookLeavesTheBrainsPlayAsItWas: without it the save hashes to CTL-932's, BEFORE_CTL_934).
        // withoutTownProjects strips it first since then.
        // CTL-936: save version 44, the offices and the government's new numbers; no brain files or votes, so the
        // play is unchanged (officesLeaveTheBrainsPlayAsItWas: without them the save hashes to CTL-934's,
        // BEFORE_CTL_936). withoutFundBook strips them first since then.
        // CTL-938: save version 45, the rates, the proposal and the government's new numbers; no brain proposes or
        // votes, so the play is unchanged (theCouncilLeavesTheBrainsPlayAsItWas: without them the save hashes to
        // CTL-936's, BEFORE_CTL_938). withoutOffices strips them first since then.
        // CTL-941: save version 46, the stories, each player's reporter and harvest mark and the news numbers; no brain
        // reports, so the play is unchanged (theReporterLeavesTheBrainsPlayAsItWas: without them the save hashes to
        // CTL-938's, BEFORE_CTL_941). withoutCouncil strips them first since then.
        // CTL-944: save version 47, each player's book and sets complete and the collection numbers; no brain reads the
        // book and no solo actor completes a set in the year, so the play is unchanged (theBookLeavesTheBrainsPlayAsItWas:
        // without them the save hashes to CTL-941's, BEFORE_CTL_944). withoutNews strips them first since then.
        // CTL-947: save version 48, the fiesta budget, the Treasurer, recall, the last election, each Fund book entry's
        // approver and the government's new numbers; no brain proposes, asks or votes, so the play is unchanged
        // (theFiestaBudgetTreasurerAndRecallLeaveTheBrainsPlayAsItWas: without them the save hashes to CTL-944's,
        // BEFORE_CTL_947). withoutBook strips them first since then.
        // CTL-949: save version 49 and each player's plaques; plaques have no effect and no brain looks at them, so the
        // play is unchanged (thePlaquesLeaveTheBrainsPlayAsItWas: without them the save hashes to CTL-947's,
        // BEFORE_CTL_949). withoutFiesta strips them first since then.
        // CTL-950: save version 50, each player's album, photo count and frames, the night's framesArrived and the photo
        // numbers; no brain photographs, so the play is unchanged (photosLeaveTheBrainsPlayAsItWas: without them the
        // save hashes to CTL-949's, BEFORE_CTL_950). withoutPlaques strips them first since then.
        // CTL-951: save version 51 and the photo contest's fields (pinned 290362cd...).
        // CTL-956: save version 52, each player's door lock and sickness, the night's theft and sick, and the drama
        // numbers; worlds play incidents Off, so the play is unchanged (incidentsOffLeaveTheBrainsPlayAsItWas: without
        // them the save hashes to CTL-951's, BEFORE_CTL_956). withoutPhotoContest strips them first since then.
        // CTL-957: save version 53 and the drama tunables' lost-thing numbers; worlds play incidents Off, so no FIND is
        // posted and the play is unchanged (lostThingsLeaveTheBrainsPlayAsItWas: without them the save hashes to
        // CTL-956's, BEFORE_CTL_957). withoutDrama strips them first since then.
        // CTL-958: save version 54, the scandals, each player's scandalUntil, the offices' caught, each Fund book
        // entry's receipt, the night's hearing and the scandal numbers; worlds play politics Clean, so nobody skims and
        // the play is unchanged (scandalsLeaveTheBrainsPlayAsItWas: without them the save hashes to CTL-957's,
        // BEFORE_CTL_958). withoutLostThings strips them first since then.
        // CTL-962: save version 55 and the deep cave's mining numbers; the miner brain stays on floors 1–20
        // (brainMaxFloor), so the play is unchanged (theDeepCaveLeavesTheBrainsPlayAsItWas: without them the save
        // hashes to CTL-958's, BEFORE_CTL_962). withoutScandals strips them first since then.
        // CTL-965: save version 56, each player's extinguisher, scorched and cookedOn, the night's fire and the fire
        // numbers; worlds play incidents Off and no brain cooks, so the play is unchanged
        // (fireLeavesTheBrainsPlayAsItWas: without them the save hashes to CTL-962's, BEFORE_CTL_965). withoutDeepCave
        // strips them first since then.
        // CTL-967: save version 57, each player's post, postShifts and postPayDue, the state's onDuty, the night's
        // postPay, watchOnDuty and healthDeskOpen, the government's post numbers; no brain takes a post, so the play is
        // unchanged (postsLeaveTheBrainsPlayAsItWas: without them the save hashes to CTL-965's, BEFORE_CTL_967).
        // withoutFire strips them first since then.
        // CTL-969: save version 58, the relationships' crafted recipes and the festival stalls' crafted pools; no brain
        // crafts or rents a festival stall, so the play is unchanged (craftingLeavesTheBrainsPlayAsItWas: without them
        // the save hashes to CTL-967's, BEFORE_CTL_969). withoutPosts strips them first since then.
        // CTL-971: save version 59 and the family's ownLifeReputation and letterPesos; no brain has children, so the
        // play is unchanged (theYoungAdultsChoiceLeavesTheBrainsPlayAsItWas: without them the save hashes to CTL-969's,
        // BEFORE_CTL_971). withoutCrafting strips them first since then.
        // CTL-973: save version 60, each player's generation and elders, the family's lastChildNumber and the three
        // retire numbers; no brain retires, so the play is unchanged (theNextGenerationLeavesTheBrainsPlayAsItWas:
        // without them the save hashes to CTL-971's, BEFORE_CTL_973). withoutYoungAdults strips them first since then.
        // CTL-978: save version 61, each player's deviceId, look and pronoun, the world's hostDeviceId, banned and
        // maxPlayers; no brain joins, hosts or bans, so the play is unchanged (joiningLeavesTheBrainsPlayAsItWas:
        // without them the save hashes to CTL-973's, BEFORE_CTL_978). withoutNextGeneration strips them first since then.
        // CTL-979: save version 62, each player's away; no brain goes away or times out, so the play is unchanged
        // (awayPlayersLeaveTheBrainsPlayAsItWas: without it the save hashes to CTL-978's, BEFORE_CTL_979). withoutJoining
        // strips it first since then.
        // CTL-980: save version 63, each player's helpers, lastListed and awayNights, the night summary's helpers and the
        // helper tunables; no brain hires helpers or goes away, so the play is unchanged
        // (helpersLeaveTheBrainsPlayAsItWas: without them the save hashes to CTL-979's, BEFORE_CTL_980). withoutAway
        // strips them first since then.
        // CTL-989: save version 64, each player's boardTradesToday and each night summary's boardTrades; the engine reads
        // neither, so the play is unchanged (boardTradesLeaveTheBrainsPlayAsItWas: without them the save hashes to
        // CTL-980's, BEFORE_CTL_989). withoutHelpers strips them first since then.
        // CTL-994: save version 65, each player's rank, each night summary's rankUp, the RANK_UP notices and the town
        // tunables; no brain reads them, so the play is unchanged (ranksLeaveTheBrainsPlayAsItWas: without them the
        // save hashes to CTL-989's, BEFORE_CTL_994). withoutBoardTrades strips them first since then.
        // CTL-995: save version 66, the world's townLevel, townLevelSince and growthPace, each night summary's
        // townLevelUp, the town tunables' level numbers and each project's legacy flag; no brain reads them and the
        // NORMAL pace is 100%, so the play is unchanged (townLevelsLeaveTheBrainsPlayAsItWas: without them the save
        // hashes to CTL-994's, BEFORE_CTL_995). withoutRanks strips them first since then.
        // CTL-997: save version 67, the legacy rows in the government's projects and projectOrder, the town tunables'
        // legacyDemandPercent and legacyFromYear, and legacyDonors; no brain reads them and no sim world opens them, so
        // the play is unchanged (legacyProjectsLeaveTheBrainsPlayAsItWas: without them the save hashes to CTL-995's,
        // BEFORE_CTL_997). withoutTownLevels strips them first since then.
        // CTL-998: save version 68, fairEntries, fairWonOn and the town tunables' fair numbers; no brain enters the fair
        // and no sim world holds one, so the play is unchanged (theRegionalFairLeavesTheBrainsPlayAsItWas: without them
        // the save hashes to CTL-997's, BEFORE_CTL_998). withoutLegacy strips them first since then.
        // CTL-1000: save version 69 and the town tunables' routes (read only; no brain reads them), so the play is
        // unchanged (theRegionMapLeavesTheBrainsPlayAsItWas: without them the save hashes to CTL-998's, BEFORE_CTL_1000).
        // withoutFair strips them first since then.
        // CTL-1001: save version 70, each player's vehicle (null) and the town tunables' vehicles; no brain buys or
        // rides one, so the play is unchanged (theBicycleLeavesTheBrainsPlayAsItWas: without them the save hashes to
        // CTL-1000's, BEFORE_CTL_1001). withoutRoutes strips them first since then.
        // CTL-1002: save version 71, each player's vehicles (empty) and riding (null) in place of vehicle, the quarry trip's
        // tripCargoKg (null) and the vehicle table; no brain buys or rides one, so the play is unchanged
        // (theBicycleLeavesTheBrainsPlayAsItWas strips them too: the save still hashes to BEFORE_CTL_1001).
        // CTL-1003: save version 72, each player's license and licenseTestedOn (null) and the vehicle tunables' license
        // numbers; no brain takes the test, so the play is unchanged (theBicycleLeavesTheBrainsPlayAsItWas strips them
        // too: the save still hashes to BEFORE_CTL_1001).
        // CTL-1004: save version 73, each player's lease and leaseEnded (null), the night summary's fuel and lease (0) and the vehicle
        // table's motor rows and fuelHikePercent; no brain buys, leases or rides one, so the play is unchanged
        // (theBicycleLeavesTheBrainsPlayAsItWas strips them too: the save still hashes to BEFORE_CTL_1001).
        // CTL-1005: save version 74, the vehicle tunables' breakdown, repair, mechanic and storm numbers and the night
        // summary's vehiclesBroke (empty) and vehicleDamage (empty); no brain owns a vehicle, so the play is unchanged
        // (theBicycleLeavesTheBrainsPlayAsItWas strips them too: the save still hashes to BEFORE_CTL_1001).
        // CTL-1008: save version 75, each player's franchise (null), the empty terminal and the vehicle tunables'
        // transport numbers; no brain buys a franchise or drives, so the play is unchanged
        // (theBicycleLeavesTheBrainsPlayAsItWas strips them too: the save still hashes to BEFORE_CTL_1001).
        // CTL-1010: save version 76, each player's vehicleOrder (null), the night summary's vehicleArrived (null), the
        // vehicle table's multicab and jeepney rows (townLevel, professional on every row) and the professional test's
        // numbers; no brain buys, orders or rides, so the play is unchanged (theBicycleLeavesTheBrainsPlayAsItWas strips
        // them too: the save still hashes to BEFORE_CTL_1001).
        // CTL-1011: save version 77, each player's routeFranchise (null) and tripsToday (empty) and the vehicle
        // tunables' jeepney numbers; no brain buys a route franchise or drives the jeepney, so the play is unchanged
        // (theBicycleLeavesTheBrainsPlayAsItWas strips them too: the save still hashes to BEFORE_CTL_1001).
        // CTL-1012: save version 78, each player's driver (null) and the vehicle tunables' driver numbers; no brain hires
        // a driver, so the play is unchanged (theBicycleLeavesTheBrainsPlayAsItWas strips them too: the save still hashes
        // to BEFORE_CTL_1001).
        // CTL-1013: save version 79, each player's fleet and leasedOut (empty), the lease offers (empty), the night's
        // boundary (0) and the vehicle tunables' boundary and fleet numbers; no brain leases, so the play is unchanged
        // (theBicycleLeavesTheBrainsPlayAsItWas strips them too: the save still hashes to BEFORE_CTL_1001).
        // CTL-1014: save version 80, the request tunables' haul numbers (the chance 0: worlds play hauls off) and each
        // request's to (null) and pickedUp (false); no brain hauls, so the play is unchanged
        // (theBicycleLeavesTheBrainsPlayAsItWas strips them too: the save still hashes to BEFORE_CTL_1001;
        // haulsLeaveTheBrainsPlayAsItWas plays them on).
        // CTL-1017: save version 81, each player's trades (null) and furniture built (empty), the furniture tunables'
        // trades numbers and the workbench's price; no brain buys materials, enrols, builds or sells furniture, so the
        // play is unchanged (theBicycleLeavesTheBrainsPlayAsItWas strips them too: the save still hashes to
        // BEFORE_CTL_1001).
        // CTL-1018: save version 82, the request tunables' repair numbers; no REPAIR is rolled without a Trades-certified
        // human and no brain enrols, so the play is unchanged (theBicycleLeavesTheBrainsPlayAsItWas strips them too).
        // CTL-1021: save version 83, the request tunables' vehicleRepair numbers; nobody asks for a player mechanic
        // (brains never), so the play is unchanged (theBicycleLeavesTheBrainsPlayAsItWas strips them too).
        // CTL-1022: save version 84, each vehicle row's rainSlowed and the vehicle tunables' rainSlowPercent; no brain
        // owns or rides a vehicle, so the play is unchanged (theBicycleLeavesTheBrainsPlayAsItWas strips them too).
        // CTL-1023: save version 85, the photo tunables' XP numbers and each player's photoXpToday; no brain takes a
        // photo or a post, so the play is unchanged (theBicycleLeavesTheBrainsPlayAsItWas strips them too).
        // CTL-1024: save version 86, the growing pains numbers (played off), the City projects' rows, order and
        // townLevel, painsRunning and the night's pains; no sim world reaches City, so the play is unchanged
        // (theBicycleLeavesTheBrainsPlayAsItWas strips them too).
        // CTL-1025: save version 87, the franchise cap, trafficSince and trafficCapNights; pains are played off, so
        // the play is unchanged (theBicycleLeavesTheBrainsPlayAsItWas strips them too).
        // CTL-1026: save version 88, the mined kg ring (the miners' days logged), clean-up turns, cleanUntil, the quarry
        // quota and each player's minedGramsToday; pains are played off, so the play is unchanged
        // (theBicycleLeavesTheBrainsPlayAsItWas strips them too).
        // CTL-1028: save version 89, the fair's score numbers, Carmen and Rudy in fairVillagers and each animal's
        // fedYesterday; no brain enters the fair (FairBrainTest), so the play is unchanged
        // (theBicycleLeavesTheBrainsPlayAsItWas strips them too).
        // CTL-1030: save version 90, the upkeep numbers (played off), closedBuildings and the night's closures; nothing
        // is paid or closes, so the play is unchanged (theBicycleLeavesTheBrainsPlayAsItWas strips them too).
        // CTL-1032: save version 91, the barber shop's starts and the police and firefighter numbers; no brain works a
        // town job and solo stays a Village, so the play is unchanged (theBicycleLeavesTheBrainsPlayAsItWas strips them).
        // CTL-1034: save version 92, the Health and Tech unlock numbers; no brain earns Health or Tech XP, so the play is
        // unchanged (theBicycleLeavesTheBrainsPlayAsItWas strips them).
        const val SOLO_SEED_1_DAY_112 = "c3892ab991a212e4bd2c9ba7c6fe942610ede77f33f819f09d93ac17a7c86acd"

        /** CTL-1000's pin (the save before the bicycle), given back without CTL-1001's fields. */
        const val BEFORE_CTL_1001 = "81b5159ac5062b7d6c9e1b0a0d60365c32c4f112f6346ddee10938e77432f60f"

        /** CTL-998's pin (the save before the region map), given back without CTL-1000's fields. */
        const val BEFORE_CTL_1000 = "7b05a68031701a88432520a12547ef52f7c90fbd6f1ec0204e7a4fd5a97f6927"

        /** CTL-997's pin (the save before the regional fair), given back without CTL-998's fields. */
        const val BEFORE_CTL_998 = "3ebc9ab9af26e60be366d21e8c84183e8f8d12519f801edf9d31072d40558442"

        /** CTL-995's pin (the save before legacy projects), given back without CTL-997's fields. */
        const val BEFORE_CTL_997 = "0508569b808309472b0e6b47c781bada0309de52d4d43e00704a013cb14c0308"

        /** CTL-994's pin (the save before town levels), given back without CTL-995's fields. */
        const val BEFORE_CTL_995 = "e77958c481b7f40cd30c195cb0a617b87dd8df3ddd85dc0276a83d789e77032e"

        /** CTL-989's pin (the save before ranks), given back without CTL-994's fields. */
        const val BEFORE_CTL_994 = "c790263db5e19a8236a10414458012420990b7e3879f2e39792f04b063030163"

        /** CTL-980's pin (the save before board trades were logged), given back without CTL-989's fields. */
        const val BEFORE_CTL_989 = "65e9ca2164ca11c0256925f0e41101058db9e543ee4896ba1802391dabdd2f83"

        /** CTL-979's pin (the save before helpers), given back without CTL-980's fields. */
        const val BEFORE_CTL_980 = "e5f398a6d09f00be1da6bc1d44a6ce4f300d840b6b1611d3d80eb5c8d66f5d78"

        /** CTL-978's pin (the save before away players), given back without CTL-979's fields. */
        const val BEFORE_CTL_979 = "4da320fcb01e760e57ce97f5e1276a433c36e16d0453d52ee90d804a0eed9ffa"

        /** CTL-973's pin (the save before joining a server world), given back without CTL-978's fields. */
        const val BEFORE_CTL_978 = "d7c13ac56312dc7760fdf51e612bb5df54f2cc8f74707abbc4e1b822999a064a"

        /** CTL-971's pin (the save before the next generation), given back without CTL-973's fields. */
        const val BEFORE_CTL_973 = "c4fcbd2bf5e74ad6697a41485074b066f0188a81f1d9784db5595036b38c516c"

        /** CTL-969's pin (the save before the young adult's choice), given back without CTL-971's fields. */
        const val BEFORE_CTL_971 = "722224bcbeeb85da9f061fc66fb24398592c305d3b867c23b28666f4ff506a62"

        /** CTL-967's pin (the save before jewelry crafting), which the save gives back with CTL-969's fields left out. */
        const val BEFORE_CTL_969 = "84a43e3a201fe7771d371d5e71187178d6c593eb8c37ea8805c5da73c790cfea"

        /** CTL-965's pin (the save before the posts), which the save gives back with CTL-967's fields left out. */
        const val BEFORE_CTL_967 = "1593ad9cd4809c6620852537d7b446f4448cdc2963ab0b7ccfdff34994bd5edb"

        /** CTL-962's pin (the save before fire), which the save gives back with CTL-965's fields left out. */
        const val BEFORE_CTL_965 = "4e400b1366b8f3359afc6a8d92f7b0d5ed45eb0eafae326c54a2e9aec6dde5f8"

        /** CTL-958's pin (the save before the deep cave), which the save gives back with CTL-962's numbers left out. */
        const val BEFORE_CTL_962 = "13d31827cb471a2bd8db635321dfa566df7e6dc2d57937db5952eb56bfe398bf"

        /** CTL-957's pin (the save before scandals), which the save gives back with CTL-958's fields left out. */
        const val BEFORE_CTL_958 = "d626b38cbdd41ced1403148cf1e8caf6d7a1e9bee0f5ab50895e647c93eca2dd"

        /** CTL-956's pin (the save before lost things), which the save gives back with CTL-957's numbers left out. */
        const val BEFORE_CTL_957 = "988d3c907b88a06748fd07be4fc36c47966736f7e47ae1c5cea37cefe866c657"

        /** CTL-951's pin (the save before incidents), which the save gives back with CTL-956's fields left out. */
        const val BEFORE_CTL_956 = "290362cdb68d375030064208083028b0f12921fbc93bcf3dfdb273f066951420"

        /** CTL-950's pin (the save before the photo contest), which the save gives back with CTL-951's fields left out. */
        const val BEFORE_CTL_951 = "ec06107259a7ec39d9efc3239c34ee915309333ccf517a1c64564edc088c3b66"

        /** CTL-949's pin (the save before photos), which the save gives back with them left out. */
        const val BEFORE_CTL_950 = "2724d01fe0fd852f66c2feab34c8fdd88f21a8e807ba29c4f00a5df8c0247c68"

        /** CTL-947's pin (the save before the plaques), which the save gives back with them left out. */
        const val BEFORE_CTL_949 = "502e6098637725bb8c102c6fa1a5783bd9199084a1c22ce28d7bc7336d27f8a4"

        /** CTL-944's pin (the save before the fiesta budget, Treasurer and recall), which the save gives back with them left out. */
        const val BEFORE_CTL_947 = "7e4ac6bdf0947b74e908a03ced4a95727f2cb6ab3b14a9a2e957b2d8aa1e6522"

        /** CTL-941's pin (the save before the collection book), which the save gives back with it left out. */
        const val BEFORE_CTL_944 = "8e8de05def1afa0825dccee5eb399186403c004c7b86c9a22a1ec7a536a549af"

        /** CTL-938's pin (the save before the reporter), which the save gives back with it left out. */
        const val BEFORE_CTL_941 = "2ed06acb70628b8f85b468d6023023815bcc837aa32b77d6ee902e6c73471469"

        /** CTL-936's pin (the save before the council), which the save gives back with it left out. */
        const val BEFORE_CTL_938 = "37583177d7d3867277dcd929d1e8379141b91bafc41f9edda094493e8ffbb7c6"

        /** CTL-934's pin (the save before offices), which the save gives back with them left out. */
        const val BEFORE_CTL_936 = "b2c1602bdd909094c96dc75755673b727e9e5eb50b7fff1cc7c492de231a3e03"

        /** CTL-932's pin (the save before the Fund book), which the save gives back with it left out. */
        const val BEFORE_CTL_934 = "ad2c6753060416d4976c31745853c63140ca6dd5d718bddf3677fc6cee919203"

        /** CTL-930's pin (the save before town projects), which the save gives back with their fields left out. */
        const val BEFORE_CTL_932 = "739eaad7f1526a3e7cba67f613b584c3e87edd5df8eaedefa5baa9ddd3778936"

        /** CTL-929's pin (the save before the roast pig), which the save gives back with its fields left out. */
        const val BEFORE_CTL_930 = "12da99f266f6cd07153bc71237cc6fa694336243c8cd1fb9eff33a90665f7cb3"

        /** CTL-927's pin (the save before the jeweler), which the save gives back with its fields left out. */
        const val BEFORE_CTL_928 = "45cf0e1cf015dc93794a06409679bc93f671c0e8e8c208f2096fd28c5681cfb0"

        /** CTL-925's pin (the save before festival stalls), which the save gives back with their fields left out. */
        const val BEFORE_CTL_926 = "7cf90305548243c730303b67dd865fba3c5c65998f73179f73f80ddce6825ac5"

        /** CTL-923's pin (the save before the pantry), which the save gives back with the two recipes left out. */
        const val BEFORE_CTL_924 = "aee2e82d5a06f802311b09c26ee1f6264785b1040bcafd683c88c5f56008daab"

        /** CTL-919's save with each request's requester left out (CTL-920). */
        const val BEFORE_CTL_920 = "a9c7a91778279426492444325b836faff47e28e08841b54fb41e463688bb5c4d"

        /** CTL-915's pin (the save before school), which the save gives back with the school's numbers left out. */
        const val BEFORE_CTL_918 = "eaf0b6feb7e09fc61491aaf3736dce531118b6ee627c67efde37489af7a29c34"

        /** CTL-907's pin (the save before the family), which the save gives back with the family left out. */
        const val BEFORE_CTL_915 = "ec3778394593fec83fadc4cbb90e981e5ef284e6e613d62ea111e15f538b403f"

        /** CTL-905's pin (the save before pets), which the save gives back with the pets left out. */
        const val BEFORE_CTL_907 = "213ccdca2ca8815a72eb03285d19403e07654ee0b66075028aaf4aa7e4d979da"

        /** CTL-904's pin (the save before chores), which the save gives back with the chores left out. */
        const val BEFORE_CTL_905 = "8edfa5c414a3ba66ff909922ba6f6ea6787b47efee1cab453fcfb8611d81c76e"

        /** CTL-901's pin (the save before the wedding), which the save gives back with the wedding left out. */
        const val BEFORE_CTL_902 = "4d9c769445047b0f5f6655c5fb97167f32bc914a0a0d061699947757966759a3"

        /** CTL-900's pin (the save before rings), which the save gives back with the rings left out. */
        const val BEFORE_CTL_901 = "c4b5e192af56f21ced3fe764ecb459a2a43105b1e2fcc216fdd7215c9253c559"

        /** CTL-898's pin (the save before dating), which the save gives back with dating left out (requesters left out, CTL-920). */
        const val BEFORE_CTL_899 = "d3956da20c909cccdf45a572374caf01897e0383422107156700e5bd7553c5a9"

        /** CTL-896's save with each request's requester left out (CTL-897). */
        const val BEFORE_CTL_897 = "d3956da20c909cccdf45a572374caf01897e0383422107156700e5bd7553c5a9"

        /** The pin before CTL-894 (CTL-891's and CTL-892's), which the save gives back with the heart events left out. */
        const val BEFORE_CTL_894 = "1ea5bea16e06172feef9f5251ca5637437d1240a149cd45c2e0da65cdf5f5bc3"

        /** The pin before CTL-891 (CTL-889's and CTL-890's), which a fixes-off save gives back without their fields. */
        const val BEFORE_CTL_891 = "61f1e69902e59c14b3acc7adf6e39a453ef55ff7dac010cc4c9c2fbf6d28f95a"

        /** The pin before CTL-889 (CTL-888's), which the save gives back with the food carts left out. */
        const val BEFORE_CTL_889 = "b5b46a0d8633ee25b427b7ecd5300859e4808e7b921dd700084371943c57f10c"

        /** The pin before CTL-888 (CTL-886's), which the save gives back with the storage left out. */
        const val BEFORE_CTL_888 = "a810b456d9a6b76013ec316272f69a687e0c8124b557de74b8b2fe1fb32ece1e"

        /** The pin before CTL-886 (CTL-867's), which the save gives back with the cooking tunables left out. */
        const val BEFORE_CTL_886 = "c11162f2a3c779f377b05773d36ecf37820d8c7d356477b3c447c437927ec25b"

        /** The pin before CTL-867 (CTL-880's), which the save gives back with the contests left out. */
        const val BEFORE_CTL_867 = "99ae98fd291d9d41c24bcd8aeba8482a4e3720eb668098a9bb2440ac0af670c5"

        /** The pin before CTL-880 (CTL-866's), which the save gives back with Today's goals left out. */
        const val BEFORE_CTL_880 = "609538906bbe9eb41eb33b69130aaadfc55f07dc0d53e2f14badb507a3d7a75a"

        /** The pin before CTL-865 (CTL-884's), which the save gives back with the requests left out. */
        const val BEFORE_CTL_865 = "6fa0ea728e72b17cf66a40b024d3a34183ce9a8c13efde685371cecdbad496cb"

        /**
         * The pin with CTL-883's tunable left out of the save: CTL-882's until CTL-884 moved the play (5e06d5a6…8f0e
         * then).
         */
        const val BEFORE_CTL_883 = "4dd576335f20fd5626ec30533818d05b690917dc47fc9bef7ad9a7539ad6acf7"
    }
}
