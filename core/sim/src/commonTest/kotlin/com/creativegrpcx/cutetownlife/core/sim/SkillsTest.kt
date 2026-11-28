package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.CARROT
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.PUMPKIN
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.TOMATO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SkillsTest {
    private val GameState.player: Player get() = players.single()

    private fun GameState.withPlayer(change: (Player) -> Player) = copy(players = listOf(change(player)))

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, action)
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    /** [skill] at exactly [xp] whole points. */
    private fun GameState.withXp(skill: Skill, xp: Long) =
        withPlayer { it.copy(skillMilliXp = it.skillMilliXp + (skill to xp * 1_000)) }

    @Test
    fun levelsFollowTheXpTable() {
        assertEquals(1, levelFor(0))
        assertEquals(1, levelFor(99))
        assertEquals(2, levelFor(100))
        assertEquals(3, levelFor(350))
        assertEquals(5, levelFor(3_500))
        assertEquals(9, levelFor(39_999))
        assertEquals(10, levelFor(40_000))
        assertEquals(10, levelFor(1_000_000)) // capped at 10; the XP is kept
    }

    /** A player with [plots] growing tomatoes, none watered yet. */
    private fun withGrowingPlots(role: Role?, plots: Int): GameState {
        val growing = Plot.Growing(
            TOMATO,
            daysGrown = 0,
            wateredToday = false,
            daysNeeded = 4,
            yieldUnits = 18,
            regrowsLeft = 0,
        )
        // Watering is cheapened to 1 stamina here: 40 plots at the real 3 need more than a day's stamina.
        return GameState.new(seed = 1).withPlayer { it.copy(role = role, plots = List(plots) { growing }) }
            .let { it.copy(tunables = it.tunables.copy(waterCost = Cost(minutes = 5, stamina = 1))) }
    }

    private fun waterAll(start: GameState): GameState =
        start.player.plots.indices.fold(start) { state, i -> state.act(Action.Water(i)) }

    @Test
    fun watering40PlotsInADayGives35XpAndTheFarmer43() {
        val anyone = waterAll(withGrowingPlots(role = null, plots = 40)).player
        assertEquals(35_000, anyone.skillMilliXp[Skill.FARMING]) // 30 x 1 + 10 x 0.5
        assertEquals(35, anyone.xp(Skill.FARMING))

        val farmer = waterAll(withGrowingPlots(Role.FARMER, plots = 40)).player
        assertEquals(43_750, farmer.skillMilliXp[Skill.FARMING]) // 35 x 1.25
        assertEquals(43, farmer.xp(Skill.FARMING)) // rounded down
    }

    @Test
    fun theRepeatCountStartsAgainEachDay() {
        val first = waterAll(withGrowingPlots(role = null, plots = 31))
        assertEquals(30_500, first.player.skillMilliXp[Skill.FARMING])
        val nextDay = first.act(Action.Sleep).withPlayer { player ->
            player.copy(plots = player.plots.map { (it as Plot.Growing).copy(wateredToday = false) })
        }
        assertEquals(emptyMap(), nextDay.player.actionsToday)
        assertEquals(30_500 + 30_500, waterAll(nextDay).player.skillMilliXp[Skill.FARMING])
    }

    @Test
    fun eachActivityGivesItsXpInItsSkill() {
        val farm = GameState.newFarmer(seed = 1).withPlayer { it.copy(role = null) }
            .act(Action.Plant(0, TOMATO))
            .act(Action.Water(0))
        assertEquals(2, farm.player.xp(Skill.FARMING)) // plant 1 + water 1
        val ready = farm.withPlayer { p -> p.copy(plots = listOf(Plot.Ready(TOMATO, 4, 18, 0)) + p.plots.drop(1)) }
        assertEquals(4, ready.act(Action.Harvest(0)).player.xp(Skill.FARMING)) // + harvest 2

        val barn = GameState.newButcher(seed = 1).withPlayer {
            it.copy(
                role = null,
                livestockPermit = true,
                feedGrams = 10_000,
                animals = listOf(Animal(1, AnimalKind.CHICKEN, fedDays = 7)),
            )
        }
        val fed = barn.act(Action.FeedAnimals)
        assertEquals(1, fed.player.xp(Skill.LIVESTOCK))
        assertEquals(3, fed.act(Action.Butcher(1)).player.xp(Skill.LIVESTOCK)) // + butcher 2

        val trader = GameState.new(seed = 1).withPlayer {
            it.copy(clock = Clock.at(6, 0), cash = 5_000, stall = Stall(), inventory = Inventory.of(TOMATO to 10L))
        }
        val traded = trader.act(Action.BuyWholesale(TOMATO, 5)).act(Action.SellWholesale(TOMATO, 5))
        assertEquals(2, traded.player.xp(Skill.BUSINESS)) // two trades
        assertEquals(4, traded.act(Action.StockStall(TOMATO, 5, Tier.FAIR)).player.xp(Skill.BUSINESS)) // + stock 2

        assertEquals(30, GameState.new(seed = 1).act(Action.WorkShift(Job.PORTER)).player.xp(Skill.LABOR))
    }

    @Test
    fun aPremiumSaleGivesFiveBusinessXpThatNight() {
        val stall = GameState.new(seed = 1).withPlayer {
            it.copy(clock = Clock.at(5, 45), stall = Stall(), inventory = Inventory.of(TOMATO to 30L))
        }
        val premium = stall.act(Action.StockStall(TOMATO, 30, Tier.PREMIUM)).act(Action.Sleep)
        assertEquals(2 + 5, premium.player.xp(Skill.BUSINESS))
        val fair = stall.act(Action.StockStall(TOMATO, 30, Tier.FAIR)).act(Action.Sleep)
        assertEquals(2, fair.player.xp(Skill.BUSINESS))
    }

    @Test
    fun aCoreRoleEarnsAQuarterMoreInItsCoreSkill() {
        val worker = GameState.newWorker(seed = 1).act(Action.WorkShift(Job.PORTER)).player
        assertEquals(37_500, worker.skillMilliXp[Skill.LABOR]) // 30 x 1.25
        val farmerShift = GameState.newFarmer(seed = 1).act(Action.WorkShift(Job.PORTER)).player
        assertEquals(30_000, farmerShift.skillMilliXp[Skill.LABOR], "Labor isn't the farmer's core skill")
    }

    // The four unlocks, each refused one XP below its level and allowed at it.

    @Test
    fun farmingTwoUnlocksCarrotAndPumpkinSeeds() {
        val farm = GameState.newFarmer(seed = 1).withPlayer { it.copy(role = null) }
        listOf(CARROT, PUMPKIN).forEach { crop ->
            val below = farm.withXp(Skill.FARMING, 99)
            assertEquals(
                Outcome(below, Rejection.SkillTooLow(Skill.FARMING, needed = 2)),
                reduce(below, Action.Plant(0, crop)),
            )
            assertEquals(
                crop,
                (farm.withXp(Skill.FARMING, 100).act(Action.Plant(0, crop)).player.plots[0] as Plot.Growing).cropId,
            )
        }
        // Day-1 seeds need no level.
        assertEquals(1, farm.act(Action.Plant(0, TOMATO)).player.xp(Skill.FARMING))
    }

    @Test
    fun livestockTwoUnlocksPigs() {
        val barn = GameState.newButcher(seed = 1).withPlayer { it.copy(livestockPermit = true) }
        val below = barn.withXp(Skill.LIVESTOCK, 99)
        assertEquals(
            Rejection.SkillTooLow(Skill.LIVESTOCK, needed = 2),
            reduce(below, Action.BuyAnimal(AnimalKind.PIG)).rejection,
        )
        assertEquals(
            AnimalKind.PIG,
            barn.withXp(Skill.LIVESTOCK, 100).act(Action.BuyAnimal(AnimalKind.PIG)).player.animals.single().kind,
        )
    }

    @Test
    fun laborTwoCutsShiftStaminaToTwentyThree() {
        val anyone = GameState.new(seed = 1)
        assertEquals(100 - 25, anyone.withXp(Skill.LABOR, 99).act(Action.WorkShift(Job.PORTER)).player.stamina)
        assertEquals(100 - 23, anyone.withXp(Skill.LABOR, 100).act(Action.WorkShift(Job.PORTER)).player.stamina)
    }

    @Test
    fun laborFourMakesAForeman() {
        val anyone = GameState.new(seed = 1)
        assertEquals(280, anyone.withXp(Skill.LABOR, 999).act(Action.WorkShift(Job.PORTER)).player.wagesDue)
        assertEquals(400, anyone.withXp(Skill.LABOR, 1_000).act(Action.WorkShift(Job.PORTER)).player.wagesDue)
    }

    @Test
    fun businessTwoHagglesFivePercentOffWholesaleBuys() {
        val buyer = GameState.new(seed = 1).withPlayer { it.copy(clock = Clock.at(6, 0), cash = 10_000) }
        val full = Wholesale.buyTotal(Balance.DEFAULT, Balance.DEFAULT.basePopulation, TOMATO, 120, 20, Clock.at(6, 0))
        val haggled = Wholesale.buyTotal(
            Balance.DEFAULT,
            Balance.DEFAULT.basePopulation,
            TOMATO,
            120,
            20,
            Clock.at(6, 0),
            discountPercent = 5,
        )
        fun paidAt(xp: Long) =
            10_000 - buyer.withXp(Skill.BUSINESS, xp).act(Action.BuyWholesale(TOMATO, 20)).player.cash
        assertEquals(full, paidAt(99))
        assertEquals(haggled, paidAt(100))
        assertEquals(full * 0.95, haggled.toDouble(), 1.0)
    }

    @Test
    fun shiftsLevelLaborUpOverTime() {
        var state = GameState.newWorker(seed = 1)
        repeat(3) { state = state.act(Action.WorkShift(Job.PORTER)).act(Action.Sleep) }
        assertEquals(112, state.player.xp(Skill.LABOR)) // 3 x 37.5
        assertEquals(2, state.player.level(Skill.LABOR))
        assertEquals(GameDate(4), state.date)
        assertEquals(100 - 23, state.act(Action.WorkShift(Job.PORTER)).player.stamina)
    }
}
