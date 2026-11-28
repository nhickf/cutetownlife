package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.CHICKEN_MEAT
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.PORK
import kotlin.math.floor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** CTL-315: a grown animal sold live to the butcher shop, at half its meat's wholesale value. */
class LiveSaleTest {
    private val t = Balance.DEFAULT
    private val GameState.player: Player get() = players.single()

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, action)
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun withAnimals(vararg animals: Animal): GameState = GameState.newButcher(seed = 1).let { state ->
        state.copy(players = listOf(state.player.copy(animals = animals.toList(), clock = Clock.at(7, 0))))
    }

    private val readyPig = Animal(id = 1, kind = AnimalKind.PIG, fedDays = 21)

    @Test
    fun aReadyPigPaysHalfItsPorkAtTodaysWholesalePrice() {
        val state = withAnimals(readyPig)
        val stock = state.wholesaleStock.getValue(PORK)
        val expected = floor(32 * Wholesale.sellPrice(t, state.population, PORK, stock) * 0.5).toLong()
        assertEquals(expected, state.livePrice(AnimalKind.PIG))
        val sold = state.act(Action.SellAnimal(1))
        assertEquals(state.player.cash + expected, sold.player.cash)
        assertEquals(expected, sold.player.flowsToday[MoneyFlow.ANIMAL_SALES])
        assertEquals(FlowClass.FAUCET, MoneyFlow.ANIMAL_SALES.flowClass)
        assertTrue(sold.player.animals.isEmpty())
        // The animal doesn't add to the market's meat.
        assertEquals(state.wholesaleStock, sold.wholesaleStock)
        assertEquals(sold.player.inventory, state.player.inventory)

        // More pork in the market pays less; a shortage pays more.
        val glut = state.copy(wholesaleStock = state.wholesaleStock + (PORK to stock * 2))
        val shortage = state.copy(wholesaleStock = state.wholesaleStock + (PORK to stock / 2))
        assertTrue(glut.livePrice(AnimalKind.PIG) < expected, "${glut.livePrice(AnimalKind.PIG)} vs $expected")
        assertTrue(shortage.livePrice(AnimalKind.PIG) > expected)
        assertEquals(
            glut.livePrice(AnimalKind.PIG),
            glut.act(Action.SellAnimal(1)).player.flowsToday[MoneyFlow.ANIMAL_SALES],
        )
    }

    @Test
    fun aHenSellsForHalfItsChickenMeat() {
        val state = withAnimals(Animal(id = 2, kind = AnimalKind.CHICKEN, fedDays = 7))
        val price = Wholesale.sellPrice(t, state.population, CHICKEN_MEAT, state.wholesaleStock.getValue(CHICKEN_MEAT))
        assertEquals(floor(price * 0.5).toLong(), state.livePrice(AnimalKind.CHICKEN))
        assertNull(reduce(state, Action.SellAnimal(2)).rejection)
    }

    @Test
    fun aGrowingAnimalIsRejectedWithTheFedDaysStillNeeded() {
        val state =
            withAnimals(
                Animal(id = 1, kind = AnimalKind.PIG, fedDays = 15),
                Animal(id = 2, kind = AnimalKind.CHICKEN, fedDays = 3),
            )
        assertEquals(Rejection.StillGrowing(1, fedDaysNeeded = 6), reduce(state, Action.SellAnimal(1)).rejection)
        assertEquals(Rejection.StillGrowing(2, fedDaysNeeded = 4), reduce(state, Action.SellAnimal(2)).rejection)
        assertEquals(Rejection.NoSuchAnimal(9), reduce(state, Action.SellAnimal(9)).rejection)
    }

    @Test
    fun theSaleCostsFiveMinutesAndOneStaminaAndGivesButcheringXp() {
        assertEquals(50, t.liveSaleSharePercent)
        assertEquals(Cost(minutes = 5, stamina = 1), t.liveSaleCost)
        val state = withAnimals(readyPig)
        val sold = state.act(Action.SellAnimal(1))
        assertEquals(Clock.at(7, 5), sold.player.clock)
        assertEquals(state.player.stamina - 1, sold.player.stamina)
        val butchered = state.act(Action.Butcher(1))
        assertEquals(butchered.player.xp(Skill.LIVESTOCK), sold.player.xp(Skill.LIVESTOCK))
        assertTrue(sold.player.xp(Skill.LIVESTOCK) > state.player.xp(Skill.LIVESTOCK))
        // The quote is a pure function: reading it changes nothing.
        state.livePrice(AnimalKind.PIG)
        assertEquals(withAnimals(readyPig), state)
    }
}
