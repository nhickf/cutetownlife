package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.ItemCategory
import com.creativegrpcx.cutetownlife.core.model.ItemUnit
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.CRAB
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.EGG
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.GIANT_GROUPER
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.TILAPIA
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.TOMATO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/** CTL-607: what a player has done ([Tally]) and Grandma Pilar's first-season goals and gift (Design Review M11). */
class GoalsTest {
    private val GameState.player: Player get() = players.single()

    private fun GameState.withPlayer(change: (Player) -> Player) = copy(players = listOf(change(player)))

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, action)
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    @Test
    fun aHarvestCountsItsKg() {
        val ready = GameState.newFarmer(seed = 1).withPlayer {
            it.copy(plots = listOf(Plot.Ready(TOMATO, daysNeeded = 5, yieldUnits = 6, regrowsLeft = 0)))
        }
        val after = ready.act(Action.Harvest(0))
        assertEquals(6, after.player.tally.harvestedKg)
        assertEquals(after.player.inventory.count(TOMATO), after.player.tally.harvestedKg)
    }

    @Test
    fun eggsLaidAtNightAreCounted() {
        val night = GameState.newButcher(seed = 1).withPlayer { it.copy(feedGrams = 10_000) }
            .act(Action.FeedAnimals).act(Action.Sleep)
        assertTrue(night.player.inventory.count(EGG) > 0)
        assertEquals(night.player.inventory.count(EGG), night.player.tally.eggsCollected)
    }

    @Test
    fun shiftsAndButcheringAreCounted() {
        assertEquals(1, GameState.newWorker(seed = 1).act(Action.WorkShift(Job.PORTER)).player.tally.shiftsWorked)
        val butcher = GameState.newButcher(seed = 1)
        val hen = butcher.player.animals.first().id
        assertEquals(1, butcher.act(Action.SellAnimal(hen)).player.tally.animalsButchered)
    }

    @Test
    fun aStallThatSellsCountsTheDayAndTheUnits() {
        val vendor = GameState.newVendor(seed = 1).let { start ->
            start.withPlayer { it.copy(inventory = it.inventory.add(TOMATO, 20, start.date)) }
        }
        val night = vendor.act(Action.StockStall(TOMATO, 20, Tier.FAIR)).act(Action.Sleep)
        val sold = night.player.tally.unitsSold
        assertTrue(sold > 0)
        assertEquals(1, night.player.tally.stallSaleDays)
        assertEquals(sold, night.player.tomatoesGoneSince(vendor))
    }

    @Test
    fun theGoalsFollowTheRole() {
        val farmer = GameState.newFarmer(seed = 1).player.goalProgress().map { it.goal }
        assertEquals(
            listOf(Goal(GoalKind.HARVEST_KG, 50), Goal(GoalKind.STALL_SALE_DAYS, 5), Goal(GoalKind.SAVINGS, 5_000)),
            farmer,
        )
        val worker = GameState.newWorker(seed = 1).player.goalProgress().map { it.goal }
        assertEquals(
            listOf(Goal(GoalKind.SHIFTS_WORKED, 20), Goal(GoalKind.LABOR_LEVEL, 3), Goal(GoalKind.SAVINGS, 6_000)),
            worker,
        )
        assertEquals(listOf(30L, 1L, 6_000L), FirstSeasonGoals.of(Role.BUTCHER).map { it.target })
        assertEquals(listOf(200L, 15L, 8_000L), FirstSeasonGoals.of(Role.VENDOR).map { it.target })
    }

    @Test
    fun aGoalCompletesFromEngineState() {
        val start = GameState.newFarmer(seed = 1)
        assertFalse(start.player.goalProgress().any { it.complete })
        val done = start.withPlayer {
            it.copy(tally = Tally(harvestedKg = 52, stallSaleDays = 5), cash = 3_000, savings = 2_000)
        }
        val progress = done.player.goalProgress()
        assertTrue(progress.all { it.complete })
        assertEquals(50, progress.first().done) // capped at the target
    }

    @Test
    fun aFarmerMeetingTheGoalsGetsATier2ToolOnce() {
        val done = GameState.newFarmer(seed = 1).withPlayer {
            it.copy(tally = Tally(harvestedKg = 50, stallSaleDays = 5), cash = 5_000)
        }
        val gifted = done.act(Action.ClaimGoalGift)
        assertEquals(2, gifted.player.tool(Tool.WATERING_CAN).tier)
        assertEquals(5_000, gifted.player.cash)
        assertTrue(gifted.player.goalGiftClaimed)
        assertEquals(Rejection.GiftClaimed, reduce(gifted, Action.ClaimGoalGift).rejection)
        // A farmer with the tier 2 can gets the hoe.
        val hoe = done.withPlayer { it.copy(tools = mapOf(Tool.WATERING_CAN to HeldTool(tier = 2))) }
        assertEquals(GoalGift.Tool(Upgrade.HOE_2), FirstSeasonGoals.giftFor(hoe.player))
    }

    @Test
    fun anyOtherRoleGetsPesosAsAFaucet() {
        val done = GameState.newWorker(seed = 1).withPlayer {
            it.copy(tally = Tally(shiftsWorked = 20), skillMilliXp = mapOf(Skill.LABOR to 10_000_000), cash = 6_000)
        }
        assertTrue(done.player.goalProgress().all { it.complete })
        val gifted = done.act(Action.ClaimGoalGift)
        assertEquals(7_000, gifted.player.cash)
        assertEquals(1_000, gifted.player.flowsToday[MoneyFlow.GOAL_GIFT])
        assertEquals(FlowClass.FAUCET, MoneyFlow.GOAL_GIFT.flowClass)
    }

    @Test
    fun noGiftBeforeTheGoalsOrAfterTheFirstSeason() {
        val start = GameState.newFarmer(seed = 1)
        assertEquals(Rejection.GoalsNotMet, reduce(start, Action.ClaimGoalGift).rejection)
        val late = start.withPlayer { it.copy(tally = Tally(harvestedKg = 50, stallSaleDays = 5), cash = 5_000) }
            .copy(date = GameDate(GameDate.DAYS_PER_SEASON + 1))
        assertEquals(Rejection.GoalsNotMet, reduce(late, Action.ClaimGoalGift).rejection)
        assertTrue(late.player.inFirstSeason(GameDate(GameDate.DAYS_PER_SEASON)))
    }

    /** A new fisher at 06:00 by the pond. */
    private fun fisher(seed: Int = 1) = GameState.newFisher(seed).withPlayer { it.copy(clock = Clock.at(6, 0)) }

    @Test
    fun theFishersGoalsAreFishKgFishingLevelAndSavings() {
        assertEquals(
            listOf(Goal(GoalKind.FISH_KG, 60), Goal(GoalKind.FISHING_LEVEL, 3), Goal(GoalKind.SAVINGS, 6_000)),
            fisher().player.goalProgress().map { it.goal },
        )
    }

    @Test
    fun theFishTallyCountsTheWholeKgThatReachTheBag() {
        // Casts: the tally follows the bag's kilos, part kilos only once the creel has a whole one.
        val day = (1..6).fold(fisher()) { s, _ -> s.act(Action.Cast(FishingSpot.POND)) }
        val fish = Catalog.all.filter { it.category == ItemCategory.FISH && it.unit == ItemUnit.KG }.map { it.id }
        val bagKg = { p: Player -> fish.sumOf { p.inventory.count(it) } }
        assertTrue(bagKg(day.player) > 0, "six casts land some fish")
        assertEquals(bagKg(day.player), day.player.tally.fishKg)
        // The night rounds the creel's part kilos into the bag, and counts them.
        val creel = day.withPlayer {
            it.copy(fishing = it.fishing.copy(creel = listOf(CreelEntry(TILAPIA, Quality.NORMAL, 600))))
        }
        val night = creel.act(Action.Sleep).player
        assertEquals(day.player.tally.fishKg + 1, night.tally.fishKg)
        // A fish counted in pieces counts its weight; the traps' crab counts like any catch.
        val grouper = fisher().player.landed(GIANT_GROUPER, Quality.NORMAL, 10_000, GameDate(1))
        assertEquals(10, grouper.tally.fishKg)
        val crab = fisher().player.landed(CRAB, Quality.NORMAL, 2_300, GameDate(1))
        assertEquals(2, crab.tally.fishKg)
    }

    @Test
    fun theFishersGoalsCompleteFromEngineState() {
        val start = fisher()
        assertFalse(start.player.goalProgress().any { it.complete })
        val done = start.withPlayer {
            it.copy(
                tally = Tally(fishKg = 61),
                skillMilliXp = mapOf(Skill.FISHING to Balance.XP_FOR_LEVEL[2] * 1_000),
                cash = 6_000,
            )
        }
        assertEquals(3, done.player.level(Skill.FISHING))
        val progress = done.player.goalProgress()
        assertTrue(progress.all { it.complete })
        assertEquals(listOf(60L, 3L, 6_000L), progress.map { it.done })
        // One kg or one level short is not done.
        val short = done.withPlayer { it.copy(tally = Tally(fishKg = 59)) }
        assertFalse(short.player.goalProgress().first().complete)
    }

    @Test
    fun aFisherMeetingTheGoalsGetsTheTier2RodOrPesosOnceItOwnsOne() {
        val done = fisher().withPlayer {
            it.copy(
                tally = Tally(fishKg = 60),
                skillMilliXp = mapOf(Skill.FISHING to Balance.XP_FOR_LEVEL[2] * 1_000),
                cash = 6_000,
            )
        }
        assertEquals(GoalGift.Tool(Upgrade.ROD_2), FirstSeasonGoals.giftFor(done.player))
        val gifted = done.act(Action.ClaimGoalGift)
        assertEquals(2, gifted.player.tool(Tool.ROD).tier)
        assertTrue(gifted.player.owns(Upgrade.ROD_2))
        assertEquals(6_000, gifted.player.cash)
        assertEquals(Rejection.GiftClaimed, reduce(gifted, Action.ClaimGoalGift).rejection)
        // A fisher that bought the tier 2 rod gets ₱1,000.
        val rodded = done.withPlayer { it.copy(tools = it.tools + (Tool.ROD to HeldTool(tier = 2))) }
        assertEquals(GoalGift.Pesos(1_000), FirstSeasonGoals.giftFor(rodded.player))
        val paid = rodded.act(Action.ClaimGoalGift)
        assertEquals(7_000, paid.player.cash)
        assertEquals(1_000, paid.player.flowsToday[MoneyFlow.GOAL_GIFT])
    }

    @Test
    fun aSaveFromBeforeTheFishersGoalsLoadsWithAZeroFishTally() {
        val saved = Json.parseToJsonElement(SaveCodec.encode(fisher())).jsonObject
        val state = saved.getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val goals = tunables.getValue("goals").jsonObject
        val oldGoals = JsonObject(goals + ("byRole" to JsonObject(goals.getValue("byRole").jsonObject - "FISHER")))
        val players = JsonArray(
            state.getValue("players").jsonArray.map { p ->
                val tally = p.jsonObject.getValue("tally").jsonObject
                JsonObject(p.jsonObject + ("tally" to JsonObject(tally - "fishKg")))
            },
        )
        val old = JsonObject(
            state + ("players" to players) +
                ("tunables" to JsonObject(tunables + ("goals" to oldGoals))),
        )
        val v11 = JsonObject(mapOf("version" to JsonPrimitive(11), "state" to old)).toString()
        val result = SaveCodec.decode(v11)
        assertIs<DecodeResult.Ok>(result)
        assertEquals(11, result.fromVersion)
        assertEquals(0, result.state.player.tally.fishKg)
        assertEquals(Balance.DEFAULT.goals, result.state.tunables.goals)
        assertEquals(fisher().player.goalProgress(), result.state.player.goalProgress())
        // A world that set its own fisher goals keeps them.
        val own = Balance.DEFAULT.goals.copy(
            byRole = Balance.DEFAULT.goals.byRole + (Role.FISHER to listOf(Goal(GoalKind.FISH_KG, 10))),
        )
        val custom = GameState.newFisher(1, Balance.DEFAULT.copy(goals = own))
        val text = SaveCodec.encode(custom).replace("\"version\":${SaveCodec.CURRENT_VERSION}", "\"version\":11")
        assertEquals(own, assertIs<DecodeResult.Ok>(SaveCodec.decode(text)).state.tunables.goals)
    }

    /** Units the stall sold, from the inventory: what was listed less what came back. */
    private fun Player.tomatoesGoneSince(before: GameState): Long =
        before.player.inventory.count(TOMATO) - inventory.count(TOMATO)
}
