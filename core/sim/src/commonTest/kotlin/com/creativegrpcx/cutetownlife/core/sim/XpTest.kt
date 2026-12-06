package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Design Review B5: XP per unit, the tutorial bonus, automated work. */
class XpTest {
    private val t = Balance.DEFAULT
    private val GameState.player: Player get() = players.single()

    private fun GameState.withPlayer(change: (Player) -> Player) = copy(players = listOf(change(player)))

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, action)
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun Player.milli(skill: Skill) = skillMilliXp[skill] ?: 0L

    @Test
    fun feedingEightChickensPaysEightTimesThePerAnimalValue() {
        val barn = GameState.new(seed = 1).withPlayer {
            it.copy(
                livestockPermit = true,
                coopCapacity = 8,
                feedGrams = 100_000,
                animals = List(8) { i -> Animal(i + 1, AnimalKind.CHICKEN) },
            )
        }
        val fed = barn.act(Action.FeedAnimals).player
        assertEquals(8 * t.xpPerAction.getValue(XpAction.FEED) * 1_000, fed.milli(Skill.LIVESTOCK))
        assertEquals(8, fed.actionsToday[XpAction.FEED]) // the repeat count is per animal
    }

    @Test
    fun aLayingHenPaysPerEggCollected() {
        val hens = GameState.new(seed = 1).withPlayer {
            it.copy(animals = List(3) { i -> Animal(i + 1, AnimalKind.CHICKEN, fedDays = 7, fedToday = true) })
        }.copy(tunables = t.copy(stormTenthsPerSeason = emptyMap()))
        val night = hens.act(Action.Sleep).player
        assertEquals(3, night.inventory.count(ItemIds.EGG))
        assertEquals(3 * t.xpPerAction.getValue(XpAction.COLLECT) * 1_000, night.milli(Skill.LIVESTOCK))
    }

    @Test
    fun sellingTenUnitsAtTheStallGivesTenBusinessXp() {
        val stall = GameState.new(seed = 1).withPlayer {
            it.copy(clock = Clock.at(5, 45), stall = Stall(), inventory = Inventory.of(ItemIds.TOMATO to 10L))
        }.act(Action.StockStall(ItemIds.TOMATO, 10, Tier.FAIR))
        val stocked = stall.player.milli(Skill.BUSINESS)
        val night = stall.act(Action.Sleep)
        val sale = night.lastNight!!.players.single().sales.single()
        assertEquals(10, sale.sold)
        // 1 per unit sold and 5 per haggle (CTL-604), no core bonus.
        assertEquals((10L + 5L * sale.haggles) * 1_000, night.player.milli(Skill.BUSINESS) - stocked)
        assertEquals(1, t.xpPerAction.getValue(XpAction.SELL))
        assertEquals(5, t.xpPerAction.getValue(XpAction.HAGGLE))
        assertEquals(40, t.xpPerAction.getValue(XpAction.BUTCHER)) // CTL-830 (was 60)
    }

    @Test
    fun repeatsPastThirtyPayHalfPerUnit() {
        val player = Player(id = "p", name = "P", cash = 0)
        val fed40 = player.gainXp(t, XpAction.FEED, units = 40)
        val each = t.xpPerAction.getValue(XpAction.FEED) * 1_000
        assertEquals(30 * each + 10 * each / 2, fed40.milli(Skill.LIVESTOCK))
        // Already past 30 today: every unit at half.
        val later = fed40.gainXp(t, XpAction.FEED, units = 4)
        assertEquals(4 * each / 2, later.milli(Skill.LIVESTOCK) - fed40.milli(Skill.LIVESTOCK))
    }

    @Test
    fun automatedWorkPaysHalf() {
        val player = Player(id = "p", name = "P", cash = 0)
        val byHand = player.gainXp(t, XpAction.WATER, units = 4).milli(Skill.FARMING)
        val automated = player.gainXp(t, XpAction.WATER, units = 4, automated = true).milli(Skill.FARMING)
        assertEquals(byHand * t.automatedXpPercent / 100, automated)
        assertEquals(50, t.automatedXpPercent)
    }

    @Test
    fun aNewPlayerStartsWithTheTutorialBonusInTheCoreSkill() {
        listOf(
            GameState.newFarmer(seed = 1) to Skill.FARMING,
            GameState.newVendor(seed = 1) to Skill.BUSINESS,
            GameState.newButcher(seed = 1) to Skill.LIVESTOCK,
            GameState.newWorker(seed = 1) to Skill.LABOR,
        ).forEach { (state, skill) ->
            assertEquals(mapOf(skill to 50_000L), state.player.skillMilliXp, "$skill")
        }
        assertEquals(emptyMap(), GameState.new(seed = 1).player.skillMilliXp) // no role, no core skill
        assertEquals(GameDate.FIRST, GameState.newFarmer(seed = 1).date)
    }

    /** CTL-835: rain is the sprinkler; the plots it watered pay half the watering XP at night. */
    private fun field(weather: Weather): GameState = GameState.newFarmer(seed = 1).copy(
        weather = weather,
        tunables = t.copy(stormTenthsPerSeason = emptyMap()),
    ).withPlayer {
        val growing = Plot.Growing(ItemIds.TOMATO, daysGrown = 0, wateredToday = true, daysNeeded = 9, 10, 0)
        it.copy(
            plots = listOf(
                growing,
                growing,
                growing,
                growing.copy(wateredToday = false),
                Plot.Ready(ItemIds.TOMATO, daysNeeded = 9, yieldUnits = 10, regrowsLeft = 0),
                Plot.Empty,
            ),
        )
    }

    @Test
    fun aRainNightPaysHalfTheWateringXpPerRainWateredGrowingPlot() {
        val evening = field(Weather.RAIN)
        val before = evening.player.milli(Skill.FARMING)
        val night = evening.act(Action.Sleep).player
        // 3 rain-watered growing plots x 50% of WATER's 8 XP = 12 XP, +25% in the farmer's core skill = 15 XP.
        val perPlot = t.xpPerAction.getValue(XpAction.WATER) * t.automatedXpPercent / 100
        assertEquals(4, perPlot)
        assertEquals(
            3L * perPlot * 1_000 * (100 + t.coreSkillXpBonusPercent) / 100,
            night.milli(Skill.FARMING) - before,
        )
        assertEquals(15_000L, night.milli(Skill.FARMING) - before)
    }

    @Test
    fun aClearNightPaysNoRainXp() {
        val evening = field(Weather.CLEAR)
        val before = evening.player.milli(Skill.FARMING)
        assertEquals(before, evening.act(Action.Sleep).player.milli(Skill.FARMING))
    }

    @Test
    fun rainXpIsNotCountedAsARepeat() {
        val rained = GameState.newFarmer(seed = 1).copy(weather = Weather.RAIN).withPlayer {
            it.copy(plots = List(3) { Plot.Growing(ItemIds.TOMATO, 0, wateredToday = true, 9, 10, 0) })
        }.player
        val paid = rained.rainXp(t)
        assertEquals(rained.actionsToday, paid.actionsToday)
        assertEquals(15_000L, paid.milli(Skill.FARMING) - rained.milli(Skill.FARMING))
    }
}
