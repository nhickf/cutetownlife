package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.EGG
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.TOMATO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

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

    /** Units the stall sold, from the inventory: what was listed less what came back. */
    private fun Player.tomatoesGoneSince(before: GameState): Long =
        before.player.inventory.count(TOMATO) - inventory.count(TOMATO)
}
