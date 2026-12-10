package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Calendar
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.jewelerPrice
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

/** The traveling jeweler on screen (CTL-929, D-904, D-1104): the stand's hours, its sheet, Buy and the refusals. */
@OptIn(ExperimentalCoroutinesApi::class)
class JewelerViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    private val fake = FakeGameRepository()

    @BeforeTest
    fun openTheSlot() = runTest {
        fake.open(1)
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

    private suspend fun festivalDay(festival: String, at: Clock) {
        fake.update { it.copy(date = dayOf(festival)) }
        fake.act(Action.Wait(at.minutes - player.clock.minutes))
    }

    private fun WorldViewModel.openJeweler(): JewelerSheet {
        onAction(WorldAction.Moved(BY_THE_STAND))
        onAction(WorldAction.Use)
        return assertNotNull(ui.jeweler)
    }

    private fun TiledMap.stands() = sprites.filter { it.sprite == JEWELER_STAND_SPRITE }

    // ---- The stand's hours --------------------------------------------------------------------------------------

    @Test
    fun theStandIsOnTheMapOnlyOnAFestivalAfternoon() = runTest {
        val world = world()
        assertTrue(world.ui.map!!.stands().isEmpty(), "an ordinary day")
        assertNull(world.ui.jewelerAt)

        festivalDay("Christmas Festival", Clock.at(11, 0))
        assertTrue(world.ui.map!!.stands().isEmpty(), "the morning")
        assertTrue(world.ui.map!!.interactables.none { it.kind == "jeweler" })

        fake.act(Action.Wait(60))
        assertEquals(1, world.ui.map!!.stands().size)
        assertTrue(world.ui.map!!.interactables.any { it.kind == "jeweler" })
        assertNotNull(world.ui.jewelerAt, "the jeweler stands behind it")

        fake.act(Action.Wait(9 * 60))
        assertTrue(world.ui.map!!.stands().isEmpty(), "gone at 21:00")
        assertNull(world.ui.jewelerAt)
    }

    @Test
    fun theStandDoesNotTakeTheCartsSprite() = runTest {
        val world = world()
        festivalDay("Christmas Festival", Clock.at(13, 0))
        assertEquals("Prop/Food cart christmas", world.ui.map!!.sprites.single { it.name == "Food cart" }.sprite)
    }

    @Test
    fun theRealVillageMapHoldsOneJewelerPlaceholder() = runTest {
        val text =
            java.io.File("../../docs/design/maps/village-v1.tmj").takeIf { it.exists() }?.readText() ?: return@runTest
        val map = TiledMap.parse("village-v1", text)
        val jeweler = map.interactables.single { it.kind == "jeweler" }
        assertEquals("true", jeweler.properties["placeholder"])
        assertTrue(map.withFestival(null).interactables.none { it.kind == "jeweler" })
        val dressed = map.withFestival(festivalDress(dayOf("Christmas Festival"), Clock.at(13, 0), carts = true))
        assertEquals(1, dressed.stands().size)
        val grid = com.creativegrpcx.cutetownlife.core.render.CollisionGrid.of(dressed)
        // The tile west of the stand (CTL-914: on the studio's plaza the food cart stands just east of it and a
        // festival stall just under it).
        val beside = Tile(jeweler.rect.x / 16 - 1, jeweler.rect.y / 16)
        assertTrue(grid.isWalkable(beside), "$beside")
        assertEquals(Verb.Jeweler, inReach(dressed, beside, Clock.at(13, 0))?.verb)
    }

    // ---- The sheet ----------------------------------------------------------------------------------------------

    @Test
    fun theRingsTabListsFourGoodsWithPurposeAndPrice() = runTest {
        val world = world()
        festivalDay("Christmas Festival", Clock.at(13, 0))
        human { it.copy(cash = 20_000) }
        world.onAction(WorldAction.Moved(BY_THE_STAND))
        assertEquals(Verb.Jeweler, world.ui.inReach?.verb)
        val sheet = world.openJeweler()
        assertEquals(JewelerTab.Rings, sheet.tab)
        assertEquals(
            listOf(ItemIds.FRIENDSHIP_BRACELET, ItemIds.SIMPLE_RING, ItemIds.FINE_RING, ItemIds.WEDDING_BANDS),
            sheet.rows.map { it.itemId },
        )
        assertEquals(
            listOf("Ask someone out", "Propose", "Propose", "For the wedding"),
            sheet.rows.map { it.purpose },
        )
        assertEquals(
            listOf(BRACELET_SPRITE, SIMPLE_RING_SPRITE, FINE_RING_SPRITE, BANDS_SPRITE),
            sheet.rows.map { it.sprite },
        )
        val ring = sheet.rows.first { it.itemId == ItemIds.SIMPLE_RING }
        assertEquals("Simple ring", ring.name)
        assertEquals(engine.jewelerPrice(ItemIds.SIMPLE_RING), ring.unitPrice)
        assertEquals("₱4,500", ring.price)
        assertEquals(JEWELER_RINGS_NOTE, sheet.note)
        assertEquals(ItemIds.FRIENDSHIP_BRACELET, sheet.selected)
        assertTrue(world.ui.sheetOpen)

        world.onAction(WorldAction.Back)
        assertNull(world.ui.jeweler)
    }

    @Test
    fun theGemsTabListsTheGoldBarAndTheRuby() = runTest {
        val world = world()
        festivalDay("Christmas Festival", Clock.at(13, 0))
        world.openJeweler()
        world.onAction(WorldAction.SelectJewelerTab(JewelerTab.Gems))
        val sheet = assertNotNull(world.ui.jeweler)
        assertEquals(JewelerTab.Gems, sheet.tab)
        assertEquals(listOf(ItemIds.GOLD_BAR, ItemIds.RUBY), sheet.rows.map { it.itemId })
        assertEquals(listOf("A gift Ramon loves", "A gift Celine and Ivy love"), sheet.rows.map { it.purpose })
        assertEquals(listOf("Item/Gold bar", "Item/Ruby"), sheet.rows.map { it.sprite })
        assertNull(sheet.note)
        assertEquals(ItemIds.GOLD_BAR, sheet.selected, "a tab starts at its first row")

        world.onAction(WorldAction.SelectJewel(ItemIds.RUBY))
        assertEquals(ItemIds.RUBY, world.ui.jeweler?.selected)
        world.onAction(WorldAction.SelectJewelerTab(JewelerTab.Rings))
        assertEquals(ItemIds.FRIENDSHIP_BRACELET, world.ui.jeweler?.selected)
    }

    @Test
    fun theStepperPricesTheButtonAndIsLimitedByCashAndTen() = runTest {
        val world = world()
        festivalDay("Christmas Festival", Clock.at(13, 0))
        val unit = engine.jewelerPrice(ItemIds.SIMPLE_RING)
        human { it.copy(cash = unit * 3 + 10) }
        world.openJeweler()
        world.onAction(WorldAction.SelectJewel(ItemIds.SIMPLE_RING))
        assertEquals(3, world.ui.jeweler?.max)
        world.onAction(WorldAction.SetJewelAmount(2))
        assertEquals("Buy · ₱9,000", world.ui.jeweler?.button)
        world.onAction(WorldAction.SetJewelAmount(99))
        assertEquals(3, world.ui.jeweler?.amount)

        human { it.copy(cash = 1_000_000) }
        assertEquals(MAX_JEWELS, world.ui.jeweler?.max)
    }

    // ---- Buying -------------------------------------------------------------------------------------------------

    @Test
    fun buyingSendsBuyFromJewelerAndMovesBagAndCash() = runTest {
        val world = world()
        festivalDay("Christmas Festival", Clock.at(13, 0))
        human { it.copy(cash = 10_000) }
        world.openJeweler()
        world.onAction(WorldAction.SelectJewel(ItemIds.SIMPLE_RING))
        world.onAction(WorldAction.BuyJewel)
        assertEquals(1L, player.inventory.count(ItemIds.SIMPLE_RING))
        assertEquals(10_000 - 4_500, player.cash)
        assertEquals("Bought a simple ring for ₱4,500.", world.ui.toast?.message)
        assertEquals(ToastType.Positive, world.ui.toast?.type)
        assertNotNull(world.ui.jeweler, "the sheet stays open")
    }

    @Test
    fun buyingTwoAndAGem() = runTest {
        val world = world()
        festivalDay("Christmas Festival", Clock.at(13, 0))
        human { it.copy(cash = 20_000) }
        world.openJeweler()
        world.onAction(WorldAction.SelectJewel(ItemIds.SIMPLE_RING))
        world.onAction(WorldAction.SetJewelAmount(2))
        world.onAction(WorldAction.BuyJewel)
        assertEquals("Bought 2 simple rings for ₱9,000.", world.ui.toast?.message)
        assertEquals(1, world.ui.jeweler?.amount, "the stepper goes back to 1")

        world.onAction(WorldAction.SelectJewelerTab(JewelerTab.Gems))
        world.onAction(WorldAction.SelectJewel(ItemIds.RUBY))
        world.onAction(WorldAction.BuyJewel)
        assertEquals(1L, player.inventory.count(ItemIds.RUBY))
        assertEquals("Bought a ruby for ₱1,350.", world.ui.toast?.message)
    }

    @Test
    fun theToastWords() {
        assertEquals("Bought a fine ring for ₱9,000.", jewelerBoughtToast(ItemIds.FINE_RING, 1, 9_000))
        assertEquals("Bought a gold bar for ₱3,300.", jewelerBoughtToast(ItemIds.GOLD_BAR, 1, 3_300))
        assertEquals("Bought 2 wedding bands for ₱12,000.", jewelerBoughtToast(ItemIds.WEDDING_BANDS, 2, 12_000))
        assertEquals("Bought 3 rubies for ₱4,050.", jewelerBoughtToast(ItemIds.RUBY, 3, 4_050))
    }

    // ---- Refusals -----------------------------------------------------------------------------------------------

    @Test
    fun shortCashDisablesBuyAndSaysWhy() = runTest {
        val world = world()
        festivalDay("Christmas Festival", Clock.at(13, 0))
        human { it.copy(cash = 100) }
        world.openJeweler()
        world.onAction(WorldAction.SelectJewel(ItemIds.SIMPLE_RING))
        val sheet = assertNotNull(world.ui.jeweler)
        assertFalse(sheet.canBuy)
        assertEquals("That costs ₱4,500; you have ₱100.", sheet.why)
        world.onAction(WorldAction.BuyJewel)
        assertEquals(sheet.why, world.ui.toast?.message)
        assertEquals(ToastType.Warning, world.ui.toast?.type)
        assertEquals(0L, player.inventory.count(ItemIds.SIMPLE_RING))
    }

    @Test
    fun aSheetOpenPastClosingSaysTheJewelerIsClosed() = runTest {
        val world = world()
        festivalDay("Christmas Festival", Clock.at(20, 40))
        human { it.copy(cash = 20_000) }
        world.openJeweler()
        fake.act(Action.Wait(25))
        val sheet = assertNotNull(world.ui.jeweler)
        assertFalse(sheet.canBuy)
        assertEquals("The jeweler sells from 12:00 to 21:00.", sheet.why)
        world.onAction(WorldAction.BuyJewel)
        assertEquals("The jeweler sells from 12:00 to 21:00.", world.ui.toast?.message)
        assertEquals(0L, player.inventory.count(ItemIds.FRIENDSHIP_BRACELET))
    }

    @Test
    fun noJewelerOnAnOrdinaryDay() = runTest {
        val world = world()
        human { it.copy(cash = 20_000) }
        world.onAction(WorldAction.Moved(BY_THE_STAND))
        assertNotEquals(Verb.Jeweler, world.ui.inReach?.verb, "the stand isn't there")
        val sheet = engine.jewelerSheet(player, JewelerView())
        assertFalse(sheet.canBuy)
        assertEquals("No food carts today.", sheet.why)
    }

    // ---- The goods elsewhere ------------------------------------------------------------------------------------

    @Test
    fun goldBarsAndRubiesAreInTheGiftPickersMiningTab() = runTest {
        val world = world()
        human {
            it.copy(
                inventory = it.inventory.add(ItemIds.GOLD_BAR, 1, engine.date).add(ItemIds.RUBY, 2, engine.date),
            )
        }
        val picker = assertNotNull(
            engine.giftPicker(player, "pilar", GiftTab.Mining, null),
        )
        assertEquals(listOf(ItemIds.GOLD_BAR, ItemIds.RUBY), picker.cells.map { it.itemId })
        assertTrue(picker.cells.all { it.enabled })
        assertNotNull(world.ui.map)
    }

    private companion object {
        /** The stand at tiles (12..13, 1): stand on (12, 2) below it. */
        val BY_THE_STAND = Tile(12, 2)
    }
}
