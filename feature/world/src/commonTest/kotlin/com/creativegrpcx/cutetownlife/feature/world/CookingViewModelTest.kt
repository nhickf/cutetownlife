package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Inventory
import com.creativegrpcx.cutetownlife.core.sim.Placement
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Quality
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.xp
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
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

/** CTL-887: the kitchen counter's context button and sheet, cooking, and the bag's food by quality. */
@OptIn(ExperimentalCoroutinesApi::class)
class CookingViewModelTest {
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

    private fun human(change: (Player) -> Player) =
        game.update { s -> s.copy(players = s.players.map { if (it.human) change(it) else it }) }

    /**
     * A kitchen counter placed in the house (or only in the box), the Cooking XP [xp] (0 = level 1, 100 = 2, 350 = 3,
     * 1,000 = 4) and a bag from [bag].
     */
    private fun kitchen(placed: Boolean = true, xp: Long = 1_000, bag: (Inventory) -> Inventory = { it }) {
        human {
            val furniture = if (placed) {
                it.furniture.copy(placed = it.furniture.placed + Placement(FurnitureKind.KITCHEN_COUNTER, 3, 4))
            } else {
                it.furniture.copy(box = mapOf(FurnitureKind.KITCHEN_COUNTER to 1))
            }
            it.copy(
                furniture = furniture,
                skillMilliXp = mapOf(Skill.COOKING to xp * 1_000),
                inventory = bag(it.inventory),
            )
        }
    }

    private fun Inventory.stock(vararg goods: Pair<String, Long>): Inventory =
        goods.fold(this) { bag, (id, n) -> bag.add(id, n, engine.date) }

    /** Into the house and beside the counter, below its middle. */
    private fun WorldViewModel.besideTheCounter() {
        onAction(WorldAction.Moved(HOUSE_DOOR))
        onAction(WorldAction.Moved(BESIDE_COUNTER))
    }

    private fun WorldViewModel.openKitchen(): CookSheet {
        besideTheCounter()
        assertEquals(Verb.Cook, ui.inReach?.verb)
        onAction(WorldAction.Use)
        return assertNotNull(ui.cook)
    }

    private fun CookSheet.row(id: String) = rows.single { it.recipeId == id }

    @Test
    fun aPlacedCounterIsCookInReach() = runTest {
        kitchen()
        val world = world()
        world.besideTheCounter()

        val reach = assertNotNull(world.ui.inReach)
        assertEquals(Verb.Cook, reach.verb)
        assertNull(reach.blocked)
        assertEquals("30 min · 5 stamina", reach.cost)
        world.onAction(WorldAction.Use)
        assertNotNull(world.ui.cook)
        assertTrue(world.ui.sheetOpen)
        world.onAction(WorldAction.CloseSheet)
        assertNull(world.ui.cook)
    }

    @Test
    fun aCounterOnlyInTheBoxIsNotCook() = runTest {
        kitchen(placed = false)
        val world = world()
        world.besideTheCounter()

        assertNotEquals(Verb.Cook, world.ui.inReach?.verb)
        assertTrue(world.ui.map!!.interactables.none { it.kind == "cook" })
    }

    @Test
    fun tooTiredAndTooLateDisableTheButton() = runTest {
        kitchen()
        human { it.copy(stamina = 4) }
        val world = world()
        world.besideTheCounter()
        val tired = assertNotNull(world.ui.inReach?.blocked)
        assertEquals("Too tired", tired.label)
        assertEquals("Cooking takes 5 stamina a batch.", tired.detail)
        world.onAction(WorldAction.Use)
        assertNull(world.ui.cook, "a blocked button opens nothing")
        assertEquals("Cooking takes 5 stamina a batch.", world.ui.toast?.message)

        human { it.copy(stamina = 50, clock = Clock(Clock.DAY_LENGTH - 20)) }
        val late = assertNotNull(world.ui.inReach?.blocked)
        assertEquals("Too late", late.label)
        assertEquals("Cooking takes 30 min; it's too late today.", late.detail)
    }

    @Test
    fun theSheetListsRecipesCheapestFirstWithTheLevelLine() = runTest {
        kitchen(xp = 100) { it.stock(ItemIds.RICE to 2, ItemIds.EGG to 6) }
        val sheet = world().openKitchen()

        val expected = engine.tunables.cooking.recipes.entries.sortedBy { Catalog.item(it.value.dish).basePrice }
        assertEquals(expected.map { it.key }, sheet.rows.map { it.recipeId })
        // CTL-924 added the sweet rice cake and the seafood platter, CTL-930 the roast pig.
        assertEquals(8, sheet.rows.size)
        assertEquals("Cooking 2 · next recipe at 3", sheet.level)

        val rice = sheet.row(ItemIds.FRIED_EGG_RICE)
        assertEquals("Fried egg with rice", rice.name)
        assertEquals("Dish/Fried egg with rice", rice.sprite)
        assertEquals("+15 stamina · 3 portions", rice.summary)
        assertEquals(listOf("Rice 2 / 1 kg", "Egg 6 / 4"), rice.lines.map { it.text })
        assertTrue(rice.lines.all { it.enough })
        assertEquals("Cook · 30 min", rice.button)
        assertTrue(rice.canCook)
        assertNull(rice.why)

        val stew = sheet.row(ItemIds.VEGETABLE_STEW)
        assertEquals(
            listOf("Eggplant 0 / 1 kg", "Pumpkin 0 / 1 kg", "Tomato 0 / 1 kg"),
            stew.lines.map { it.text },
        )
        assertTrue(stew.lines.none { it.enough })
        assertFalse(stew.canCook)
        assertEquals("Not enough ingredients for that.", stew.why)
    }

    @Test
    fun theEveryRecipeLearnedLine() = runTest {
        // CTL-924: the seafood platter is learned at Cooking 6; CTL-930: the whole roast pig at Cooking 8.
        kitchen(xp = 1_000)
        assertEquals("Cooking 4 · next recipe at 6", world().openKitchen().level)
        kitchen(xp = 7_500)
        assertEquals("Cooking 6 · next recipe at 8", world().openKitchen().level)
        kitchen(xp = 20_000)
        assertEquals("Cooking 8 · every recipe learned", world().openKitchen().level)
    }

    @Test
    fun theGrilledFishLineNamesTheOldestFishHeld() = runTest {
        kitchen {
            it.add(ItemIds.TILAPIA, 2, GameDate(2)).add(ItemIds.MILKFISH, 1, GameDate(1))
        }
        val world = world()
        val fish = world.openKitchen().row(ItemIds.GRILLED_FISH)
        assertEquals(listOf("Milkfish 3 / 1 kg"), fish.lines.map { it.text })
        world.onAction(WorldAction.CloseSheet)

        human { it.copy(inventory = Inventory()) }
        assertEquals(listOf("Fish 0 / 1 kg"), world.openAgain().row(ItemIds.GRILLED_FISH).lines.map { it.text })
    }

    private fun WorldViewModel.openAgain(): CookSheet {
        onAction(WorldAction.Use)
        return assertNotNull(ui.cook)
    }

    @Test
    fun aLevelOneCookSeesTheStewLockedWithItsLevel() = runTest {
        kitchen(xp = 0) { it.stock(ItemIds.EGGPLANT to 4, ItemIds.PUMPKIN to 4, ItemIds.TOMATO to 4) }
        val sheet = world().openKitchen()

        assertEquals("Cooking 1 · next recipe at 2", sheet.level)
        val stew = sheet.row(ItemIds.VEGETABLE_STEW)
        assertTrue(stew.locked)
        assertEquals("Cooking 2", stew.lockLine)
        assertFalse(stew.canCook)
        assertNull(stew.why, "the lock line says it")
        assertFalse(sheet.row(ItemIds.FRIED_EGG_RICE).locked)
        assertNull(sheet.row(ItemIds.FRIED_EGG_RICE).lockLine)
    }

    @Test
    fun theStepperStopsAtWhatTheIngredientsTheStaminaAndTheClockAllow() = runTest {
        kitchen { it.stock(ItemIds.RICE to 5, ItemIds.EGG to 8) }
        human { it.copy(stamina = 100) }
        val world = world()
        // 8 eggs make 2 batches; rice would make 5.
        assertEquals(2, world.openKitchen().row(ItemIds.FRIED_EGG_RICE).maxBatches)

        human { it.copy(inventory = it.inventory.stock(ItemIds.EGG to 40)) }
        assertEquals(5, world.ui.cook?.row(ItemIds.FRIED_EGG_RICE)?.maxBatches, "the rice, now")

        human { it.copy(stamina = 12) }
        assertEquals(2, world.ui.cook?.row(ItemIds.FRIED_EGG_RICE)?.maxBatches, "12 stamina is 2 batches")

        human { it.copy(stamina = 100, clock = Clock(Clock.DAY_LENGTH - 70)) }
        assertEquals(2, world.ui.cook?.row(ItemIds.FRIED_EGG_RICE)?.maxBatches, "70 min is 2 batches")

        human { it.copy(clock = Clock(Clock.DAY_LENGTH - 10)) }
        val none = assertNotNull(world.ui.cook).row(ItemIds.FRIED_EGG_RICE)
        assertEquals(0, none.maxBatches)
        assertEquals(1, none.batches, "the stepper still shows 1")
        assertFalse(none.canCook)
    }

    @Test
    fun theStepperScalesTheLinesAndTheButton() = runTest {
        kitchen { it.stock(ItemIds.RICE to 5, ItemIds.EGG to 12) }
        val world = world()
        world.openKitchen()

        world.onAction(WorldAction.SetCookBatches(ItemIds.FRIED_EGG_RICE, 2))
        val two = assertNotNull(world.ui.cook).row(ItemIds.FRIED_EGG_RICE)
        assertEquals(2, two.batches)
        assertEquals(listOf("Rice 5 / 2 kg", "Egg 12 / 8"), two.lines.map { it.text })
        assertEquals("Cook · 60 min", two.button)

        world.onAction(WorldAction.SetCookBatches(ItemIds.FRIED_EGG_RICE, 9))
        val capped = assertNotNull(world.ui.cook).row(ItemIds.FRIED_EGG_RICE)
        assertEquals(3, capped.batches, "12 eggs are 3 batches")
        assertEquals("Cook · 90 min", capped.button)
    }

    @Test
    fun cookingSendsTheBatchesAndToastsThePortionsAndXp() = runTest {
        kitchen { it.stock(ItemIds.RICE to 3, ItemIds.EGG to 9) }
        val world = world()
        world.openKitchen()
        world.onAction(WorldAction.SetCookBatches(ItemIds.FRIED_EGG_RICE, 2))
        val xpBefore = player.xp(Skill.COOKING)
        val staminaBefore = player.stamina

        world.onAction(WorldAction.CookRecipe(ItemIds.FRIED_EGG_RICE))

        assertEquals(6, player.inventory.count(ItemIds.FRIED_EGG_RICE), "2 batches of 3 portions")
        assertEquals(1, player.inventory.count(ItemIds.RICE))
        assertEquals(1, player.inventory.count(ItemIds.EGG))
        assertEquals(staminaBefore - 10, player.stamina)
        val xp = player.xp(Skill.COOKING) - xpBefore
        assertTrue(xp > 0)
        assertEquals("Cooked 6 fried egg with rice · +$xp Cooking XP", world.ui.toast?.message)
        assertEquals(ToastType.Positive, world.ui.toast?.type)
        assertTrue(assertNotNull(world.ui.feedback).floats.isNotEmpty())
        val sheet = assertNotNull(world.ui.cook, "the sheet stays open")
        assertEquals(1, sheet.row(ItemIds.FRIED_EGG_RICE).batches, "the stepper is back at 1")
    }

    @Test
    fun aRefusedCookToastsTheReason() = runTest {
        kitchen { it.stock(ItemIds.RICE to 1, ItemIds.EGG to 4) }
        human { it.copy(stamina = 3) }
        val world = world()
        world.besideTheCounter()
        // The button is disabled at 3 stamina, so open the sheet at 6 and lose the stamina after.
        human { it.copy(stamina = 6) }
        world.onAction(WorldAction.Use)
        human { it.copy(stamina = 3) }
        assertFalse(assertNotNull(world.ui.cook).row(ItemIds.FRIED_EGG_RICE).canCook)
        assertEquals(
            "Too tired: that needs 5 stamina, you have 3.",
            world.ui.cook?.row(ItemIds.FRIED_EGG_RICE)?.why,
        )

        world.onAction(WorldAction.CookRecipe(ItemIds.FRIED_EGG_RICE))

        assertEquals("Too tired: that needs 5 stamina, you have 3.", world.ui.toast?.message)
        assertEquals(ToastType.Warning, world.ui.toast?.type)
        assertEquals(0, player.inventory.count(ItemIds.FRIED_EGG_RICE))
    }

    @Test
    fun theBagListsFoodByQualityWithGoldStamina() = runTest {
        human {
            it.copy(
                stamina = 20,
                inventory = it.inventory
                    .add(ItemIds.BRAISED_PORK, 1, engine.date, Quality.GOLD)
                    .add(ItemIds.BRAISED_PORK, 2, engine.date)
                    .add(ItemIds.VEGETABLE_STEW, 1, engine.date, Quality.GOLD),
            )
        }
        val world = world()
        world.onAction(WorldAction.OpenBag)
        val bag = assertNotNull(world.ui.bag)

        val rows = bag.rows.map { Triple(it.itemId, it.quality, it.stamina) }
        assertTrue(Triple(ItemIds.BRAISED_PORK, Quality.GOLD, "+48 stamina") in rows, rows.toString())
        assertTrue(Triple(ItemIds.BRAISED_PORK, Quality.NORMAL, "+40 stamina") in rows, rows.toString())
        assertTrue(Triple(ItemIds.VEGETABLE_STEW, Quality.GOLD, "+30 stamina") in rows, rows.toString())
        assertEquals("×2", bag.rows.single { it.itemId == ItemIds.BRAISED_PORK && it.quality == Quality.NORMAL }.count)
        assertEquals("×1", bag.rows.single { it.itemId == ItemIds.BRAISED_PORK && it.quality == Quality.GOLD }.count)
        assertEquals("Dish/Braised pork", dishSprite(ItemIds.BRAISED_PORK))
    }

    @Test
    fun eatSendsTheSelectedQuality() = runTest {
        human {
            it.copy(
                stamina = 20,
                inventory = it.inventory
                    .add(ItemIds.BRAISED_PORK, 1, engine.date, Quality.GOLD)
                    .add(ItemIds.BRAISED_PORK, 2, engine.date),
            )
        }
        val world = world()
        world.onAction(WorldAction.OpenBag)
        world.onAction(WorldAction.SelectFood(ItemIds.BRAISED_PORK, Quality.GOLD))
        assertEquals(Quality.GOLD, world.ui.bag?.selectedQuality)

        world.onAction(WorldAction.EatFood)

        assertEquals(68, player.stamina, "a gold braised pork gives 48")
        assertEquals(2, player.inventory.count(ItemIds.BRAISED_PORK))
        assertTrue(
            player.inventory.batches.getValue(ItemIds.BRAISED_PORK).all { it.quality == Quality.NORMAL },
            "the gold one was eaten",
        )
        assertEquals(Quality.NORMAL, world.ui.bag?.selectedQuality, "the selection falls back to the first row")
    }

    @Test
    fun theKitchenCounterRowSaysCookAtHome() = runTest {
        human { it.copy(cash = 5_000) }
        val world = world()
        game.act(Action.Wait(3 * 60 - player.clock.minutes))
        world.onAction(WorldAction.Moved(STORE_DOOR))
        world.onAction(WorldAction.Use)
        world.onAction(WorldAction.Shop)
        world.onAction(WorldAction.ChooseStoreTab(StoreTab.Furniture))
        val counter = assertNotNull(world.ui.store).rows.single {
            it.item ==
                StoreItem.Furniture(FurnitureKind.KITCHEN_COUNTER)
        }
        assertEquals("Cook at home", counter.note)
        assertEquals(KITCHEN_NOTE, counter.note)

        world.onAction(WorldAction.BuyAtStore(StoreItem.Furniture(FurnitureKind.KITCHEN_COUNTER)))
        val boxed = assertNotNull(world.ui.store).rows.single {
            it.item ==
                StoreItem.Furniture(FurnitureKind.KITCHEN_COUNTER)
        }
        assertEquals(FURNITURE_IN_BOX, boxed.note, "the box note wins")
    }

    // CTL-925: the sweet rice cake (Cooking 4) and the seafood platter (Cooking 6) on the Kitchen sheet.

    @Test
    fun theNewDishesAreLockedWithTheirLevels() = runTest {
        kitchen(xp = 100)
        val sheet = world().openKitchen()

        val cake = sheet.row(ItemIds.SWEET_RICE_CAKE)
        assertTrue(cake.locked)
        assertEquals("Cooking 4", cake.lockLine)
        assertNull(cake.why, "the lock line says it")
        assertFalse(cake.canCook)
        val platter = sheet.row(ItemIds.SEAFOOD_PLATTER)
        assertTrue(platter.locked)
        assertEquals("Cooking 6", platter.lockLine)
        assertFalse(platter.canCook)
        // Cheapest dish first: the cake (₱120) before the platter (₱900), then CTL-930's roast pig (₱6,000) last.
        val ids = sheet.rows.map { it.recipeId }
        assertTrue(ids.indexOf(ItemIds.SWEET_RICE_CAKE) < ids.indexOf(ItemIds.SEAFOOD_PLATTER))
        assertEquals(listOf(ItemIds.SEAFOOD_PLATTER, ItemIds.WHOLE_ROAST_PIG), ids.takeLast(2))
    }

    @Test
    fun cookingFourUnlocksTheCakeAndSixThePlatter() = runTest {
        kitchen(xp = 1_000) {
            it.stock(ItemIds.RICE to 1, ItemIds.COCONUT_MILK to 1, ItemIds.SUGAR to 1)
        }
        val world = world()
        val sheet = world.openKitchen()
        val cake = sheet.row(ItemIds.SWEET_RICE_CAKE)
        assertFalse(cake.locked)
        assertNull(cake.lockLine)
        assertEquals("Sweet rice cake", cake.name)
        assertEquals("Dish/Sweet rice cake", cake.sprite)
        assertEquals("+20 stamina · 4 portions", cake.summary)
        assertEquals(listOf("Rice 1 / 1 kg", "Coconut milk 1 / 1", "Sugar 1 / 1 kg"), cake.lines.map { it.text })
        assertTrue(cake.canCook)
        assertTrue(sheet.row(ItemIds.SEAFOOD_PLATTER).locked, "Cooking 4 is short of the platter's 6")
        world.onAction(WorldAction.CloseSheet)

        human {
            it.copy(
                skillMilliXp = mapOf(Skill.COOKING to 7_500_000L),
                inventory = it.inventory.stock(ItemIds.SQUID to 1, ItemIds.CRAB to 1, ItemIds.ROUND_SCAD to 1),
            )
        }
        val platter = world.openAgain().row(ItemIds.SEAFOOD_PLATTER)
        assertFalse(platter.locked)
        assertEquals("Seafood platter", platter.name)
        assertEquals("Dish/Seafood platter", platter.sprite)
        assertEquals("+50 stamina · 2 portions", platter.summary)
        assertTrue(platter.canCook)
    }

    @Test
    fun theBagListsTheNewDishes() = runTest {
        human {
            it.copy(
                stamina = 20,
                inventory = it.inventory
                    .add(ItemIds.SWEET_RICE_CAKE, 2, engine.date)
                    .add(ItemIds.SEAFOOD_PLATTER, 1, engine.date),
            )
        }
        val world = world()
        world.onAction(WorldAction.OpenBag)
        val rows = assertNotNull(world.ui.bag).rows.map { Triple(it.itemId, it.quality, it.stamina) }
        assertTrue(Triple(ItemIds.SWEET_RICE_CAKE, Quality.NORMAL, "+20 stamina") in rows, rows.toString())
        assertTrue(Triple(ItemIds.SEAFOOD_PLATTER, Quality.NORMAL, "+50 stamina") in rows, rows.toString())
    }

    // CTL-931: the whole roast pig on the Kitchen sheet, in the bag and in the gift picker.

    @Test
    fun theRoastPigIsLastAndLockedBelowCookingEight() = runTest {
        kitchen(xp = 13_000) { it.stock(ItemIds.PORK to 12) }
        val sheet = world().openKitchen()

        assertEquals(ItemIds.WHOLE_ROAST_PIG, sheet.rows.last().recipeId, "the Kitchen lists it last")
        val pig = sheet.row(ItemIds.WHOLE_ROAST_PIG)
        assertTrue(pig.locked, "Cooking 7 is short of 8")
        assertEquals("Cooking 8", pig.lockLine)
        assertNull(pig.why, "the lock line says it")
        assertFalse(pig.canCook)
        assertEquals("Whole roast pig", pig.name)
        assertEquals("Dish/Whole roast pig", pig.sprite)
        assertEquals("4 h · 20 stamina · sells at festival stalls", pig.summary)
        assertEquals(listOf("Pork 12 / 12 kg"), pig.lines.map { it.text })
    }

    @Test
    fun cookingEightUnlocksTheRoastPigOneBatchAtATime() = runTest {
        kitchen(xp = 20_000) { it.stock(ItemIds.PORK to 30) }
        human { it.copy(stamina = 100, clock = Clock.at(8, 0)) }
        val world = world()
        val pig = world.openKitchen().row(ItemIds.WHOLE_ROAST_PIG)

        assertFalse(pig.locked)
        assertNull(pig.lockLine)
        assertEquals(1, pig.maxBatches, "30 kg of pork is 2 pigs, but one batch at a time")
        assertEquals(1, pig.batches)
        assertEquals("Cook · 4 h", pig.button)
        assertTrue(pig.canCook)

        world.onAction(WorldAction.SetCookBatches(ItemIds.WHOLE_ROAST_PIG, 2))
        assertEquals(1, world.ui.cook?.row(ItemIds.WHOLE_ROAST_PIG)?.batches, "the stepper is fixed at 1")

        world.onAction(WorldAction.CookRecipe(ItemIds.WHOLE_ROAST_PIG))
        assertEquals(1, player.inventory.count(ItemIds.WHOLE_ROAST_PIG))
        assertEquals(18, player.inventory.count(ItemIds.PORK))
        assertEquals(80, player.stamina)
        assertEquals(Clock.at(12, 0), player.clock)
    }

    @Test
    fun aRoastPigLateInTheDayIsTooLate() = runTest {
        kitchen(xp = 20_000) { it.stock(ItemIds.PORK to 12) }
        human { it.copy(stamina = 100, clock = Clock(Clock.DAY_LENGTH - 3 * 60)) }
        val pig = world().openKitchen().row(ItemIds.WHOLE_ROAST_PIG)

        assertEquals(0, pig.maxBatches, "3 hours left are short of 4")
        assertFalse(pig.canCook)
        assertNotNull(pig.why)
    }

    @Test
    fun theBagShowsTheRoastPigWithoutEat() = runTest {
        human {
            it.copy(stamina = 20, inventory = it.inventory.add(ItemIds.WHOLE_ROAST_PIG, 1, engine.date))
        }
        val world = world()
        world.onAction(WorldAction.OpenBag)
        val bag = assertNotNull(world.ui.bag)

        val pig = bag.rows.single { it.itemId == ItemIds.WHOLE_ROAST_PIG }
        assertFalse(pig.edible)
        assertEquals(NOT_EATEN_LINE, pig.stamina)
        assertEquals("×1", pig.count)
        assertNull(bag.empty)
        assertEquals(ItemIds.WHOLE_ROAST_PIG, bag.selected)
        assertFalse(bag.eatShown, "no Eat button for the roast pig")
        assertFalse(bag.canEat)

        world.onAction(WorldAction.EatFood)
        assertEquals(1, player.inventory.count(ItemIds.WHOLE_ROAST_PIG), "nothing is eaten")
        assertEquals(20, player.stamina)

        human { it.copy(inventory = it.inventory.add(ItemIds.BRAISED_PORK, 1, engine.date)) }
        world.onAction(WorldAction.SelectFood(ItemIds.BRAISED_PORK, Quality.NORMAL))
        val withPork = assertNotNull(world.ui.bag)
        assertTrue(withPork.eatShown, "a dish that is eaten has Eat")
        assertTrue(withPork.canEat)
        world.onAction(WorldAction.SelectFood(ItemIds.WHOLE_ROAST_PIG, Quality.NORMAL))
        assertFalse(assertNotNull(world.ui.bag).eatShown)
    }

    @Test
    fun theGiftPickersFoodTabHoldsTheRoastPig() {
        assertTrue(GiftTab.Food.holds(Catalog.item(ItemIds.WHOLE_ROAST_PIG).category))
        assertFalse(GiftTab.Goods.holds(Catalog.item(ItemIds.WHOLE_ROAST_PIG).category))
    }

    @Test
    fun theKitchenCounterIsTheOnlyPieceThatCooks() {
        assertEquals("cook", FurnitureKind.KITCHEN_COUNTER.use)
        assertNull(FurnitureKind.TABLE.use)
    }

    private companion object {
        val STORE_DOOR = Tile(4, 0)
        val HOUSE_DOOR = Tile(6, 2)
        val BESIDE_COUNTER = Tile(4, 5)
    }
}
