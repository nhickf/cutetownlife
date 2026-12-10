package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Calendar
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.EventFrequency
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.snackMenu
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

/** The festival food cart on screen (CTL-890, D-904): the cart's hours, its sheet, the Refreshed chip, the morning line. */
@OptIn(ExperimentalCoroutinesApi::class)
class FoodCartViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    private val fake = FakeGameRepository()

    @BeforeTest
    fun openTheSlot() = runTest {
        fake.open(1)
        // No stray at the door (CTL-908): its morning line would crowd the cart's off the card.
        fake.update { s -> s.copy(players = s.players.map { if (it.human) it.copy(strayAnswered = true) else it }) }
    }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = fake, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val player get() = fake.game.value!!.player
    private val engine get() = fake.game.value!!.state

    private fun human(change: (Player) -> Player) {
        fake.update { s -> s.copy(players = s.players.map { if (it.human) change(it) else it }) }
    }

    private fun dayOf(festival: String): GameDate = Calendar.festivals.first { it.name == festival }.let { f ->
        (0 until 4 * GameDate.DAYS_PER_SEASON).map { GameDate(it + 1) }.first { Calendar.festivalOn(it) == f }
    }

    /** Today is [festival]'s day, [at] on the clock. */
    private suspend fun festivalDay(festival: String, at: Clock) {
        fake.update { it.copy(date = dayOf(festival)) }
        fake.act(Action.Wait(at.minutes - player.clock.minutes))
    }

    private fun WorldViewModel.byTheCart(): WorldViewModel {
        onAction(WorldAction.Moved(BY_THE_CART))
        return this
    }

    private fun TiledMap.carts() = sprites.filter { it.properties["festival"] == "cart" }

    private fun WorldViewModel.openCart(): FoodCartSheet {
        byTheCart().onAction(WorldAction.Use)
        return assertNotNull(ui.foodCart)
    }

    // ---- The cart's hours ---------------------------------------------------------------------------------------

    @Test
    fun theCartStandsOnlyOnAFestivalDayFromNoonToNine() = runTest {
        val world = world()
        assertTrue(world.ui.map!!.carts().isEmpty(), "an ordinary day")

        festivalDay("Planting Festival", Clock.at(11, 0))
        assertTrue(world.ui.map!!.carts().isEmpty(), "the morning")

        fake.act(Action.Wait(60))
        val cart = world.ui.map!!.carts().single()
        assertEquals("Prop/Food cart", cart.sprite)
        assertTrue(world.ui.map!!.interactables.any { it.kind == "foodcart" })

        fake.act(Action.Wait(8 * 60 + 59))
        assertEquals(Clock.at(20, 59), player.clock)
        assertEquals(1, world.ui.map!!.carts().size, "still there at 20:59")

        fake.act(Action.Wait(1))
        assertEquals(Clock.at(21, 0), player.clock)
        assertTrue(world.ui.map!!.carts().isEmpty(), "gone at 21:00")
        assertTrue(world.ui.map!!.interactables.none { it.kind == "foodcart" })
    }

    @Test
    fun noCartWithEconomyEventsOff() = runTest {
        val world = world()
        fake.update { it.copy(tunables = it.tunables.copy(economyEvents = EventFrequency.OFF)) }
        festivalDay("Planting Festival", Clock.at(13, 0))
        assertTrue(world.ui.map!!.carts().isEmpty())
    }

    @Test
    fun christmasHasTheRedBowCart() = runTest {
        val world = world()
        festivalDay("Christmas Festival", Clock.at(13, 0))
        assertEquals("Prop/Food cart christmas", world.ui.map!!.carts().single().sprite)
    }

    @Test
    fun theRainyDayBazaarsCartStandsOutside() = runTest {
        val world = world()
        festivalDay("Rainy Day Bazaar", Clock.at(13, 0))
        assertEquals("Prop/Food cart", world.ui.map!!.carts().single().sprite)
        assertTrue(world.ui.map!!.interactables.none { it.kind == "contest" }, "the table is indoors")
    }

    @Test
    fun theDressKeepsCartAndContestApartInTheFunction() {
        val dress = assertNotNull(festivalDress(GameDate(31), Clock.at(13, 0), carts = true))
        assertTrue(dress.cart)
        assertFalse(assertNotNull(festivalDress(GameDate(31), Clock.at(13, 0))).cart)
        assertEquals("Prop/Food cart christmas", cartSprite("Christmas Festival"))
    }

    @Test
    fun theRealVillageMapCarriesTheCartBesideOpenGround() = runTest {
        val text =
            java.io.File("../../docs/design/maps/village-v1.tmj").takeIf { it.exists() }?.readText() ?: return@runTest
        val map = TiledMap.parse("village-v1", text)
        val cart = map.sprites.single { it.properties["festival"] == "cart" }
        assertEquals("Prop/Food cart", cart.sprite)
        val rect = map.interactables.single { it.kind == "foodcart" }.rect
        assertTrue(map.withFestival(null).sprites.none { it.properties["festival"] == "cart" })
        val dressed = map.withFestival(festivalDress(GameDate(31), Clock.at(13, 0), carts = true))
        assertEquals(1, dressed.carts().size)
        // A walkable tile beside it reaches it, the cart blocks nothing, and the walkable ground is the same bare.
        val grid = com.creativegrpcx.cutetownlife.core.render.CollisionGrid.of(dressed)
        val beside = Tile(rect.x / 16 - 1, rect.y / 16 + 1)
        assertTrue(grid.isWalkable(beside), "$beside")
        assertEquals(Verb.Snacks, inReach(dressed, beside, Clock.at(13, 0))?.verb)
        val bare = com.creativegrpcx.cutetownlife.core.render.CollisionGrid.of(map.withFestival(null))
        assertTrue(grid.isWalkable(Tile(rect.x / 16 + 1, rect.y / 16 + 1)))
        assertTrue(bare.isWalkable(Tile(rect.x / 16 + 1, rect.y / 16 + 1)))
    }

    // ---- The sheet ----------------------------------------------------------------------------------------------

    @Test
    fun theSheetListsTheMenuWithPricesAndTheNote() = runTest {
        val world = world()
        festivalDay("Planting Festival", Clock.at(12, 30))
        assertEquals(Verb.Snacks, world.byTheCart().ui.inReach?.verb)
        val sheet = world.openCart()
        assertEquals(listOf(ItemIds.HALO_HALO, ItemIds.BIBINGKA, ItemIds.PORK_BBQ), sheet.rows.map { it.itemId })
        val first = sheet.rows.first()
        assertEquals("Halo-halo", first.name)
        assertEquals("+12 stamina", first.stamina)
        assertEquals("Snack/Halo-halo", first.sprite)
        assertEquals(engine.snackMenu().getValue(ItemIds.HALO_HALO), first.unitPrice)
        assertEquals(ItemIds.HALO_HALO, sheet.selected)
        assertEquals("Snacks make you Refreshed: actions cost 10% less stamina for 3 hours.", sheet.note)
        assertEquals("Buy · ${first.price}", sheet.button)
        assertTrue(sheet.canBuy)
        assertTrue(world.ui.sheetOpen)

        world.onAction(WorldAction.Back)
        assertNull(world.ui.foodCart)
    }

    @Test
    fun putoBumbongIsOnTheMenuOnlyAtChristmas() = runTest {
        val world = world()
        festivalDay("Christmas Festival", Clock.at(12, 30))
        val sheet = world.openCart()
        assertEquals(4, sheet.rows.size)
        assertTrue(sheet.rows.any { it.itemId == ItemIds.PUTO_BUMBONG && it.sprite == "Snack/Puto bumbong" })
    }

    @Test
    fun theStepperPricesTheButtonAndIsLimitedByCash() = runTest {
        val world = world()
        festivalDay("Planting Festival", Clock.at(12, 30))
        human { it.copy(cash = 200) }
        val unit = engine.snackMenu().getValue(ItemIds.HALO_HALO)
        world.openCart()
        assertEquals(200 / unit, world.ui.foodCart?.max?.toLong())
        world.onAction(WorldAction.SetSnackAmount(2))
        assertEquals("Buy · ₱${unit * 2}", world.ui.foodCart?.button)
        world.onAction(WorldAction.SetSnackAmount(99))
        assertEquals(world.ui.foodCart?.max, world.ui.foodCart?.amount, "clamped to what cash allows")
        world.onAction(WorldAction.SelectSnack(ItemIds.BIBINGKA))
        assertEquals(ItemIds.BIBINGKA, world.ui.foodCart?.selected)
    }

    @Test
    fun buyingSendsBuySnackAndMovesBagAndCash() = runTest {
        val world = world()
        festivalDay("Planting Festival", Clock.at(12, 30))
        human { it.copy(cash = 1_000) }
        val unit = engine.snackMenu().getValue(ItemIds.HALO_HALO)
        world.openCart()
        world.onAction(WorldAction.SetSnackAmount(2))
        world.onAction(WorldAction.BuySnack)
        assertEquals(2L, player.inventory.count(ItemIds.HALO_HALO))
        assertEquals(1_000 - 2 * unit, player.cash)
        assertEquals("Bought 2 halo-halo", world.ui.toast?.message)
        assertEquals(ToastType.Positive, world.ui.toast?.type)
        assertNotNull(world.ui.foodCart, "the sheet stays open")
        assertEquals(1, world.ui.foodCart?.amount)
    }

    @Test
    fun shortCashDisablesBuyAndSaysWhy() = runTest {
        val world = world()
        festivalDay("Planting Festival", Clock.at(12, 30))
        human { it.copy(cash = 10) }
        val sheet = world.openCart()
        assertFalse(sheet.canBuy)
        val unit = engine.snackMenu().getValue(ItemIds.HALO_HALO)
        assertEquals("That costs ₱$unit; you have ₱10.", sheet.why)
        world.onAction(WorldAction.BuySnack)
        assertEquals(sheet.why, world.ui.toast?.message)
        assertEquals(ToastType.Warning, world.ui.toast?.type)
        assertEquals(0L, player.inventory.count(ItemIds.HALO_HALO))
    }

    @Test
    fun aSheetOpenPastClosingSaysTheCartsClosedAndTheEngineRefuses() = runTest {
        val world = world()
        festivalDay("Planting Festival", Clock.at(20, 40))
        world.openCart()
        fake.act(Action.Wait(25))
        val sheet = assertNotNull(world.ui.foodCart)
        assertFalse(sheet.canBuy)
        assertEquals("The food carts sell from 12:00 to 21:00.", sheet.why)
        world.onAction(WorldAction.BuySnack)
        assertEquals("The food carts sell from 12:00 to 21:00.", world.ui.toast?.message)
    }

    // ---- The chip and the morning line --------------------------------------------------------------------------

    @Test
    fun theChipShowsWhenRefreshedWithTheEndTimeAndGoesAfterIt() = runTest {
        val world = world()
        festivalDay("Planting Festival", Clock.at(13, 40))
        human { it.copy(cash = 1_000, stamina = 20, inventory = it.inventory.add(ItemIds.HALO_HALO, 1, engine.date)) }
        assertNull(world.ui.hud?.refreshedUntil)

        fake.act(Action.Eat(ItemIds.HALO_HALO))
        val until = Clock(player.clock.minutes + 180)
        assertEquals(until, player.boost?.until, "the clock after eating + 3 hours")
        assertEquals(until.short(), world.ui.hud?.refreshedUntil)

        fake.act(Action.Wait(179))
        assertEquals(until.short(), world.ui.hud?.refreshedUntil)
        fake.act(Action.Wait(1))
        assertNull(world.ui.hud?.refreshedUntil, "over at ${until.short()}")
    }

    @Test
    fun theChipGoesAtNight() = runTest {
        val world = world()
        festivalDay("Planting Festival", Clock.at(19, 0))
        human { it.copy(stamina = 20, inventory = it.inventory.add(ItemIds.BIBINGKA, 1, engine.date)) }
        fake.act(Action.Eat(ItemIds.BIBINGKA))
        assertNotNull(world.ui.hud?.refreshedUntil)
        fake.act(Action.Sleep)
        assertNull(world.ui.hud?.refreshedUntil)
    }

    @Test
    fun theMorningCardNamesTheCartsOnAFestivalDayOnly() = runTest {
        val world = world()
        fake.update { it.copy(date = GameDate(dayOf("Planting Festival").day - 1)) }
        fake.act(Action.Sleep)
        assertTrue("Food carts at the plaza from 12:00." in assertNotNull(world.ui.morning).today)

        fake.update { it.copy(date = GameDate(dayOf("Planting Festival").day + 3)) }
        fake.act(Action.Sleep)
        assertTrue(assertNotNull(world.ui.morning).today.none { "Food carts" in it })
    }

    private companion object {
        val BY_THE_CART = Tile(17, 3)
    }
}
