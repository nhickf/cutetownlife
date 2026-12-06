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

    /** The XP table (Design Review B5): the tests check the rules on whatever values it holds. */
    private val xp = Balance.DEFAULT.xpPerAction.mapValues { it.value * 1_000 }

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
        val water = xp.getValue(XpAction.WATER)
        assertEquals(30 * water + 10 * water / 2, anyone.skillMilliXp[Skill.FARMING]) // 30 full, 10 at half
        assertEquals(35 * water / 1_000, anyone.xp(Skill.FARMING))

        val farmer = waterAll(withGrowingPlots(Role.FARMER, plots = 40)).player
        assertEquals(35 * water * 125 / 100, farmer.skillMilliXp[Skill.FARMING]) // x 1.25 in the core skill
        assertEquals(35 * water * 125 / 100 / 1_000, farmer.xp(Skill.FARMING)) // rounded down
    }

    @Test
    fun theRepeatCountStartsAgainEachDay() {
        val first = waterAll(withGrowingPlots(role = null, plots = 31))
        val day = 30 * xp.getValue(XpAction.WATER) + xp.getValue(XpAction.WATER) / 2
        assertEquals(day, first.player.skillMilliXp[Skill.FARMING])
        val nextDay = first.act(Action.Sleep).withPlayer { player ->
            player.copy(plots = player.plots.map { (it as Plot.Growing).copy(wateredToday = false) })
        }
        assertEquals(emptyMap(), nextDay.player.actionsToday)
        assertEquals(day + day, waterAll(nextDay).player.skillMilliXp[Skill.FARMING])
    }

    @Test
    fun eachActivityGivesItsXpInItsSkill() {
        fun whole(vararg actions: XpAction) = actions.sumOf { xp.getValue(it) } / 1_000
        val farm = GameState.newFarmer(seed = 1).withPlayer { it.copy(role = null, skillMilliXp = emptyMap()) }
            .act(Action.Plant(0, TOMATO))
            .act(Action.Water(0))
        assertEquals(whole(XpAction.PLANT, XpAction.WATER), farm.player.xp(Skill.FARMING))
        val ready = farm.withPlayer { p -> p.copy(plots = listOf(Plot.Ready(TOMATO, 4, 18, 0)) + p.plots.drop(1)) }
        assertEquals(
            whole(XpAction.PLANT, XpAction.WATER, XpAction.HARVEST),
            ready.act(Action.Harvest(0)).player.xp(Skill.FARMING),
        )

        val barn = GameState.newButcher(seed = 1).withPlayer {
            it.copy(
                role = null,
                skillMilliXp = emptyMap(),
                livestockPermit = true,
                feedGrams = 10_000,
                animals = listOf(Animal(1, AnimalKind.CHICKEN, fedDays = 7)),
            )
        }
        val fed = barn.act(Action.FeedAnimals)
        assertEquals(whole(XpAction.FEED), fed.player.xp(Skill.LIVESTOCK)) // one animal fed
        assertEquals(whole(XpAction.FEED, XpAction.BUTCHER), fed.act(Action.Butcher(1)).player.xp(Skill.LIVESTOCK))

        val trader = GameState.new(seed = 1).withPlayer {
            it.copy(clock = Clock.at(6, 0), cash = 5_000, stall = Stall(), inventory = Inventory.of(TOMATO to 10L))
        }
        val traded = trader.act(Action.BuyWholesale(TOMATO, 5)).act(Action.SellWholesale(TOMATO, 5))
        assertEquals(whole(XpAction.WHOLESALE_TRADE, XpAction.WHOLESALE_TRADE), traded.player.xp(Skill.BUSINESS))
        assertEquals(
            whole(XpAction.WHOLESALE_TRADE, XpAction.WHOLESALE_TRADE, XpAction.STOCK_STALL),
            traded.act(Action.StockStall(TOMATO, 5, Tier.FAIR)).player.xp(Skill.BUSINESS),
        )

        assertEquals(
            whole(XpAction.SHIFT),
            GameState.new(seed = 1).act(Action.WorkShift(Job.PORTER)).player.xp(Skill.LABOR),
        )
    }

    @Test
    fun aPremiumSaleGivesFiveBusinessXpThatNight() {
        val stall = GameState.new(seed = 1).withPlayer {
            it.copy(clock = Clock.at(5, 45), stall = Stall(), inventory = Inventory.of(TOMATO to 30L))
        }

        // The stocking, 1 per unit sold, 5 per haggle, and 5 more for a Premium listing that sold.
        fun business(tier: Tier): Pair<Long, Long> {
            val night = stall.act(Action.StockStall(TOMATO, 30, tier)).act(Action.Sleep)
            val sales = night.lastNight!!.players.single().sales
            val sold = sales.sumOf { it.sold }
            val haggles = sales.sumOf { it.haggles }
            return night.player.xp(Skill.BUSINESS) to
                (
                    xp.getValue(XpAction.STOCK_STALL) + sold * xp.getValue(XpAction.SELL) +
                        haggles * xp.getValue(XpAction.HAGGLE)
                    ) / 1_000
        }
        val (premium, premiumBase) = business(Tier.PREMIUM)
        assertEquals(premiumBase + 5, premium)
        val (fair, fairBase) = business(Tier.FAIR)
        assertEquals(fairBase, fair)
    }

    @Test
    fun aCoreRoleEarnsAQuarterMoreInItsCoreSkill() {
        val bonus = Balance.DEFAULT.tutorialBonusXp * 1_000
        val worker = GameState.newWorker(seed = 1).act(Action.WorkShift(Job.PORTER)).player
        assertEquals(bonus + xp.getValue(XpAction.SHIFT) * 125 / 100, worker.skillMilliXp[Skill.LABOR]) // x 1.25
        val farmerShift = GameState.newFarmer(seed = 1).act(Action.WorkShift(Job.PORTER)).player
        assertEquals(
            xp.getValue(XpAction.SHIFT),
            farmerShift.skillMilliXp[Skill.LABOR],
            "Labor isn't the farmer's core skill",
        )
    }

    // The four unlocks, each refused one XP below its level and allowed at it.

    @Test
    fun farmingTwoUnlocksCarrotAndPumpkinSeeds() {
        val farm = GameState.newFarmer(seed = 1).withPlayer { it.copy(role = null, skillMilliXp = emptyMap()) }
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
        assertEquals(xp.getValue(XpAction.PLANT) / 1_000, farm.act(Action.Plant(0, TOMATO)).player.xp(Skill.FARMING))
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
            barn.withXp(Skill.LIVESTOCK, 100).act(Action.BuyAnimal(AnimalKind.PIG)).player.animals.last().kind,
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
        assertEquals(375, anyone.withXp(Skill.LABOR, 999).act(Action.WorkShift(Job.PORTER)).player.wagesDue)
        assertEquals(535, anyone.withXp(Skill.LABOR, 1_000).act(Action.WorkShift(Job.PORTER)).player.wagesDue)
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
        val milli = Balance.DEFAULT.tutorialBonusXp * 1_000 + 3 * xp.getValue(XpAction.SHIFT) * 125 / 100
        assertEquals(milli / 1_000, state.player.xp(Skill.LABOR)) // the bonus + 3 core-skill shifts
        assertEquals(2, state.player.level(Skill.LABOR))
        assertEquals(GameDate(4), state.date)
        assertEquals(100 - 23, state.act(Action.WorkShift(Job.PORTER)).player.stamina)
    }
}
