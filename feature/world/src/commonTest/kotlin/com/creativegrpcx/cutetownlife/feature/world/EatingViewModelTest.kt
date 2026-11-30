package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.maxStamina
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/** Eating at Mel's eatery and from the bag through the world screen, on the real engine (CTL-606). */
@OptIn(ExperimentalCoroutinesApi::class)
class EatingViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    private val game = FakeGameRepository()

    @BeforeTest
    fun openTheSlot() = runTest { game.open(1) }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val player get() = game.game.value!!.player
    private val engine get() = game.game.value!!.state

    /** The human player changed by [change]. */
    private fun human(change: (Player) -> Player) {
        game.update { s -> s.copy(players = s.players.map { if (it.human) change(it) else it }) }
    }

    /** Noon, tired: 20 stamina and ₱1,000. */
    private suspend fun tiredAtNoon() {
        game.act(Action.Wait(7 * 60))
        human { it.copy(stamina = 20, cash = 1_000) }
    }

    /** Into the eatery, talk to Mel, then Menu. */
    private fun WorldViewModel.openMenu() {
        onAction(WorldAction.Moved(EATERY_DOOR))
        assertEquals("eatery", ui.map?.id)
        assertEquals(Verb.Shop, ui.inReach?.verb)
        onAction(WorldAction.Use)
        val talk = assertNotNull(ui.talk)
        assertEquals("Mel", talk.name)
        assertEquals("Eatery owner", talk.role)
        assertEquals("Menu", talk.shop)
        onAction(WorldAction.Shop)
    }

    @Test
    fun buyAndEatAMealAtTheEateryWhenTired() = runTest {
        tiredAtNoon()
        val world = world()
        world.openMenu()
        val sheet = assertNotNull(world.ui.eatery)
        assertEquals(engine.tunables.eating.menu, sheet.rows.map { it.itemId })
        assertEquals(MenuRow(ItemIds.FRIED_EGG_RICE, "Fried egg with rice", "₱45", "+15 stamina"), sheet.rows.first())
        assertEquals("Meals today: 0 of 3 at full value", sheet.meals)
        assertEquals("Eat here · ₱45", sheet.eatHere)
        assertTrue(sheet.canEatHere)

        world.onAction(WorldAction.SelectMeal(ItemIds.FRIED_EGG_RICE))
        world.onAction(WorldAction.OrderMeal(eatHere = true))

        assertEquals(35, player.stamina, "a ₱45 meal gives 15 stamina")
        assertEquals(955, player.cash)
        assertEquals(1, player.mealsToday)
        assertEquals("Meals today: 1 of 3", world.ui.toast?.message)
        assertEquals(ToastType.Positive, world.ui.toast?.type)
        val floats = assertNotNull(world.ui.feedback).floats
        assertTrue(FloatText(FloatKind.Stamina, 15) in floats, "+15 stamina floats over the player")
        assertTrue(FloatText(FloatKind.Money, -45) in floats)
        assertEquals("+15 stamina", FloatText(FloatKind.Stamina, 15).text)
        assertEquals("Meals today: 1 of 3 at full value", world.ui.eatery?.meals)
    }

    @Test
    fun theFourthMealAsksFirst() = runTest {
        tiredAtNoon()
        human { it.copy(mealsToday = 3) }
        val world = world()
        world.openMenu()
        assertEquals("+3 stamina", world.ui.eatery?.rows?.first()?.stamina, "the 4th meal gives 25%, rounded down")

        world.onAction(WorldAction.OrderMeal(eatHere = true))
        assertEquals(
            "Already had 3 meals today. This one gives +3 stamina, not +15.",
            world.ui.mealConfirm?.message,
        )
        assertEquals(1_000, player.cash, "nothing ordered yet")

        world.onAction(WorldAction.ConfirmMeal(eat = false))
        assertNull(world.ui.mealConfirm)
        assertEquals(20, player.stamina)

        world.onAction(WorldAction.OrderMeal(eatHere = true))
        world.onAction(WorldAction.ConfirmMeal(eat = true))
        assertEquals(23, player.stamina)
        assertEquals(4, player.mealsToday)
    }

    @Test
    fun aTakeAwayIsEatenFromTheBagUntilStaminaIsFull() = runTest {
        tiredAtNoon()
        val world = world()
        world.openMenu()
        world.onAction(WorldAction.SelectMeal(ItemIds.CHICKEN_SOUP))
        world.onAction(WorldAction.OrderMeal(eatHere = false))
        assertEquals("Chicken soup is in your bag.", world.ui.toast?.message)
        assertEquals(1, player.inventory.count(ItemIds.CHICKEN_SOUP))
        assertEquals(740, player.cash)
        assertEquals(20, player.stamina, "not eaten yet")
        world.onAction(WorldAction.CloseSheet)

        world.onAction(WorldAction.OpenBag)
        val bag = assertNotNull(world.ui.bag)
        assertEquals(listOf(FoodRow(ItemIds.CHICKEN_SOUP, "Chicken soup", "×1", "+35 stamina")), bag.rows)
        assertTrue(bag.canEat)
        world.onAction(WorldAction.EatFood)
        assertEquals(55, player.stamina)
        assertEquals(0, player.inventory.count(ItemIds.CHICKEN_SOUP))
        assertEquals("No food in the bag. Mel's eatery sells meals to take away.", world.ui.bag?.empty)

        // At full stamina Eat is disabled (D-1301) and the engine refuses it with its reason.
        human {
            it.copy(
                stamina = it.maxStamina(engine.tunables),
                inventory = it.inventory.add(ItemIds.FRUIT_SHAKE, 1, engine.date),
            )
        }
        val full = assertNotNull(world.ui.bag)
        assertEquals("Stamina is full", full.eat)
        assertFalse(full.canEat)
        val outcome = game.act(Action.Eat(ItemIds.FRUIT_SHAKE))
        assertNotNull(outcome?.rejection)
    }

    @Test
    fun theEateryIsClosedBeforeSix() = runTest {
        val world = world()
        world.onAction(WorldAction.Moved(EATERY_DOOR))
        assertNull(world.ui.clerk, "Mel isn't at the counter yet")
        val closed = assertNotNull(world.ui.inReach?.blocked)
        assertEquals("Closed", closed.label)
        assertEquals("Mel: Kitchen's closed, sorry! Open 06:00–21:00.", closed.detail)
    }

    private companion object {
        val EATERY_DOOR = Tile(8, 0)
    }
}
