package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.CHICKEN_SOUP
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.FRIED_EGG_RICE
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.TOMATO
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.VEGETABLE_STEW
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** CTL-606: eating (Design Review M4's meal cap) from the bag and at Mel's eatery. */
class EatingTest {
    private val GameState.player: Player get() = players.single()

    private fun GameState.withPlayer(change: (Player) -> Player) = copy(players = listOf(change(player)))

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, action)
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    /** At 12:00 with 20 stamina, ₱2,000 and five vegetable stews (+25 each) in the bag. */
    private val hungry = GameState.newFarmer(seed = 1).withPlayer {
        it.copy(
            clock = Clock.at(12, 0),
            stamina = 20,
            cash = 2_000,
            inventory = it.inventory.add(VEGETABLE_STEW, 5, GameState.newFarmer(1).date),
        )
    }

    @Test
    fun aMealFromTheBagRestoresItsStaminaAndTakesTenMinutes() {
        val fed = hungry.act(Action.Eat(VEGETABLE_STEW))
        assertEquals(45, fed.player.stamina)
        assertEquals(4, fed.player.inventory.count(VEGETABLE_STEW))
        assertEquals(1, fed.player.mealsToday)
        assertEquals(Clock.at(12, 10), fed.player.clock)
        assertEquals(hungry.player.cash, fed.player.cash)
    }

    @Test
    fun theFourthMealGivesQuarterValueRoundedDown() {
        val three = hungry.act(Action.Eat(VEGETABLE_STEW)).act(Action.Eat(VEGETABLE_STEW))
            .act(Action.Eat(VEGETABLE_STEW))
        assertEquals(95, three.player.stamina)
        val fourth = three.withPlayer { it.copy(stamina = 20) }.act(Action.Eat(VEGETABLE_STEW))
        assertEquals(20 + 25 * 25 / 100, fourth.player.stamina) // +6, not +25 (D-1301)
        assertEquals(4, fourth.player.mealsToday)
        assertEquals(6, fourth.tunables.mealValue(three.player, VEGETABLE_STEW))
    }

    @Test
    fun staminaRisesOnlyToTheMaximum() {
        val near = hungry.withPlayer { it.copy(stamina = 90) }.act(Action.Eat(VEGETABLE_STEW))
        assertEquals(Balance.MAX_STAMINA, near.player.stamina)
        // House upgrade 1 raises the maximum, and food fills up to it.
        val house = hungry.withPlayer { it.copy(stamina = 100, houseUpgrade1 = true) }.act(Action.Eat(VEGETABLE_STEW))
        assertEquals(100 + hungry.tunables.houseUpgrade1Stamina, house.player.stamina)
    }

    @Test
    fun eatingAtMaxStaminaIsRefusedWithAReason() {
        val full = hungry.withPlayer { it.copy(stamina = Balance.MAX_STAMINA) }
        val outcome = reduce(full, Action.Eat(VEGETABLE_STEW))
        assertEquals(Rejection.StaminaFull(Balance.MAX_STAMINA), outcome.rejection)
        assertEquals(full, outcome.state)
        assertEquals(
            Rejection.StaminaFull(Balance.MAX_STAMINA),
            reduce(full, Action.OrderMeal(FRIED_EGG_RICE, eatHere = true)).rejection,
        )
        // A take-away can still be bought on a full stomach.
        assertEquals(
            1,
            full.act(Action.OrderMeal(FRIED_EGG_RICE, eatHere = false)).player.inventory.count(FRIED_EGG_RICE),
        )
    }

    @Test
    fun onlyFoodHeldCanBeEaten() {
        val withTomato = hungry.withPlayer { it.copy(inventory = it.inventory.add(TOMATO, 1, hungry.date)) }
        assertEquals(Rejection.NotFood(TOMATO), reduce(withTomato, Action.Eat(TOMATO)).rejection)
        assertEquals(Rejection.NotEnoughGoods(CHICKEN_SOUP, 0), reduce(hungry, Action.Eat(CHICKEN_SOUP)).rejection)
    }

    @Test
    fun theMealCountResetsAtNight() {
        val four = (1..4).fold(hungry) { s, _ ->
            s.withPlayer { it.copy(stamina = 20) }.act(Action.Eat(VEGETABLE_STEW))
        }
        assertEquals(4, four.player.mealsToday)
        val morning = four.act(Action.Sleep)
        assertEquals(hungry.date.day + 1, morning.date.day)
        assertEquals(0, morning.player.mealsToday)
        val first = morning.withPlayer { it.copy(stamina = 20) }.act(Action.Eat(VEGETABLE_STEW))
        assertEquals(45, first.player.stamina) // full value again
    }

    @Test
    fun mealsAtTheEateryAreBoughtAndEatenThere() {
        val eaten = hungry.act(Action.OrderMeal(FRIED_EGG_RICE, eatHere = true))
        assertEquals(2_000 - 45L, eaten.player.cash) // a ₱45 meal...
        assertEquals(35, eaten.player.stamina) // ...gives 15 stamina
        assertEquals(1, eaten.player.mealsToday)
        assertEquals(0, eaten.player.inventory.count(FRIED_EGG_RICE))
        assertEquals(-45L, eaten.player.flowsToday[MoneyFlow.MEALS])
        assertEquals(FlowClass.SINK, MoneyFlow.MEALS.flowClass)
        assertEquals(Clock.at(12, 20), eaten.player.clock) // the order (10 min) and the meal (10 min)

        val takeAway = hungry.act(Action.OrderMeal(CHICKEN_SOUP, eatHere = false))
        assertEquals(2_000 - 260L, takeAway.player.cash)
        assertEquals(20, takeAway.player.stamina)
        assertEquals(0, takeAway.player.mealsToday)
        assertEquals(1, takeAway.player.inventory.count(CHICKEN_SOUP))
    }

    @Test
    fun theEateryKeepsItsHoursMenuAndPrices() {
        fun at(clock: Clock) =
            reduce(hungry.withPlayer { it.copy(clock = clock) }, Action.OrderMeal(FRIED_EGG_RICE, true))
        assertEquals(Rejection.EateryClosed, at(Clock.at(5, 50)).rejection)
        assertNull(at(Clock.at(6, 0)).rejection)
        assertNull(at(Clock.at(20, 50)).rejection)
        assertEquals(Rejection.EateryClosed, at(Clock.at(20, 55)).rejection)
        assertEquals(Rejection.NotOnMenu(TOMATO), reduce(hungry, Action.OrderMeal(TOMATO, true)).rejection)
        val broke = hungry.withPlayer { it.copy(cash = 40) }
        assertEquals(
            Rejection.NotEnoughCash(needed = 45, available = 40),
            reduce(broke, Action.OrderMeal(FRIED_EGG_RICE, true)).rejection,
        )
        // Inflation raises the menu like every other shop price.
        assertEquals(50, hungry.copy(priceIndexPermille = 1_100).mealPrice(FRIED_EGG_RICE))
    }
}
