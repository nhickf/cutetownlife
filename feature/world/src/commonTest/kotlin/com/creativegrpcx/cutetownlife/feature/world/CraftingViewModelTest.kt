package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Calendar
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.StallSale
import com.creativegrpcx.cutetownlife.core.sim.Tier
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.craftPrice
import com.creativegrpcx.cutetownlife.core.sim.festivalPool
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/** Jewelry crafting on screen (CTL-970, D-1104): the forge's Craft section, its refusals, the stall and the gifts. */
@OptIn(ExperimentalCoroutinesApi::class)
class CraftingViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    private class Recording(private val fake: FakeGameRepository) : GameRepository by fake {
        val sent = mutableListOf<Action>()

        override suspend fun act(action: Action): Outcome? {
            if (action !is Action.ClaimDailyGoal) sent += action
            return fake.act(action)
        }
    }

    private val fake = FakeGameRepository()
    private val game = Recording(fake)

    @BeforeTest
    fun openTheSlot() = runTest {
        fake.open(1)
        fake.update { s -> s.copy(players = s.players.map { if (it.human) it.copy(strayAnswered = true) else it }) }
        human { it.copy(cash = 20_000, stamina = 500) }
    }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val player get() = fake.game.value!!.player
    private val engine get() = fake.game.value!!.state

    private fun human(change: (Player) -> Player) {
        fake.update { s -> s.copy(players = s.players.map { if (it.human) change(it) else it }) }
    }

    private fun hold(itemId: String, count: Long = 1) = human {
        it.copy(inventory = it.inventory.add(itemId, count, engine.date))
    }

    private fun mining6() = human { it.copy(skillMilliXp = it.skillMilliXp + (Skill.MINING to 900_000_000L)) }

    private suspend fun at(clock: Clock) {
        fake.act(Action.Wait(clock.minutes - player.clock.minutes))
        game.sent.clear()
    }

    private fun WorldViewModel.openForge() {
        onAction(WorldAction.Moved(ORE_ROW_DOOR))
        onAction(WorldAction.Moved(BY_THE_FORGE))
        onAction(WorldAction.Use)
        onAction(WorldAction.ChooseForgeTab(ForgeTab.Jewelry))
    }

    private fun rows() = engine.jewelrySheet(player).craft.associateBy { it.itemId }

    private fun why(itemId: String) = rows().getValue(itemId).button.why

    @Test
    fun theCraftSectionListsFourPiecesInOrder() = runTest {
        at(Clock.at(9, 0))
        val world = world()
        world.openForge()
        val craft = assertNotNull(world.ui.smelt?.jewelry?.craft)
        assertEquals(
            listOf(ItemIds.COPPER_RING, ItemIds.SILVER_NECKLACE, ItemIds.JADE_CHARM, ItemIds.RUBY_RING),
            craft.map { it.itemId },
        )
        assertEquals(
            listOf("Item/Copper ring", "Item/Silver necklace", "Item/Jade charm", "Item/Ruby ring"),
            craft.map { it.sprite },
        )
        assertEquals(
            listOf(
                "1 copper bar + 1 quartz + ₱50",
                "2 silver bars + ₱100",
                "1 jade + 1 silver bar + ₱150",
                "1 ruby + 1 gold bar + ₱200",
            ),
            craft.map { it.recipe },
        )
        assertEquals(
            listOf("Mining 3 · 30 min", "Mining 5 · 30 min", "Mining 6 · 30 min", "Mining 6 · 45 min"),
            craft.map { it.detail },
        )
        assertEquals(
            listOf("Craft · ₱50", "Craft · ₱100", "Craft · ₱150", "Craft · ₱200"),
            craft.map {
                it.button.label
            },
        )
        assertEquals(listOf("Jade 0 / 1", "Silver bar 0 / 1"), craft[2].have)
        assertEquals("A green charm on a silver chain.", craft[2].line)
        assertEquals(150L, engine.craftPrice(ItemIds.JADE_CHARM))
    }

    @Test
    fun theReasonsFollowTheEnginesOrder() = runTest {
        at(Clock.at(9, 0))
        assertEquals("Mining 6", why(ItemIds.JADE_CHARM))
        mining6()
        assertEquals("No jade", why(ItemIds.JADE_CHARM))
        hold(ItemIds.JADE)
        assertEquals("No silver bar", why(ItemIds.JADE_CHARM))
        assertEquals("No silver bar", why(ItemIds.SILVER_NECKLACE))
        hold(ItemIds.SILVER_BAR)
        assertEquals("Need 2 silver bars", why(ItemIds.SILVER_NECKLACE))
        assertEquals(null, why(ItemIds.JADE_CHARM))
        human { it.copy(cash = 100) }
        assertEquals("Not enough cash", why(ItemIds.JADE_CHARM))
        human { it.copy(cash = 20_000) }
        val closes = engine.tunables.mining.blacksmithCloses
        at(Clock(closes.minutes - 20))
        assertEquals("Too late", why(ItemIds.JADE_CHARM))
        at(Clock.at(22, 0))
        assertEquals("Forge closed", why(ItemIds.JADE_CHARM))
    }

    @Test
    fun craftingMakesThePieceAndToastsTheXp() = runTest {
        at(Clock.at(9, 0))
        mining6()
        hold(ItemIds.JADE)
        hold(ItemIds.SILVER_BAR, 2)
        val world = world()
        world.openForge()
        world.onAction(WorldAction.CraftJewelry(ItemIds.JADE_CHARM))
        assertEquals(listOf<Action>(Action.CraftJewelry(ItemIds.JADE_CHARM)), game.sent)
        assertEquals(1L, player.inventory.count(ItemIds.JADE_CHARM))
        assertEquals(0L, player.inventory.count(ItemIds.JADE))
        assertEquals(1L, player.inventory.count(ItemIds.SILVER_BAR))
        assertEquals(19_850L, player.cash)
        assertEquals("Crafted a jade charm. +16 Mining XP", world.ui.toast?.message)
        assertEquals(ToastType.Positive, world.ui.toast?.type)
    }

    @Test
    fun aDisabledTapToastsWhyAndSendsNothing() = runTest {
        at(Clock.at(9, 0))
        val world = world()
        world.openForge()
        world.onAction(WorldAction.CraftJewelry(ItemIds.RUBY_RING))
        assertEquals("Mining 6", world.ui.toast?.message)
        assertEquals(ToastType.Warning, world.ui.toast?.type)
        assertTrue(game.sent.isEmpty())
    }

    // ---- The festival stall, the gifts, the night's lines -------------------------------------------------------

    private fun dayOf(festival: String): GameDate = Calendar.festivals.first { it.name == festival }.let { f ->
        (0 until 4 * GameDate.DAYS_PER_SEASON).map { GameDate(it + 1) }.first { Calendar.festivalOn(it) == f }
    }

    @Test
    fun theFestivalStallListsACraftedPieceAtItsCatalogPrice() = runTest {
        val world = world()
        fake.update { it.copy(date = dayOf("Village Fiesta")) }
        at(Clock.at(13, 0))
        hold(ItemIds.RUBY_RING)
        world.onAction(WorldAction.Moved(BY_SLOT_0))
        world.onAction(WorldAction.Use)
        world.onAction(WorldAction.ConfirmRentStall(rent = true))
        val sheet = assertNotNull(world.ui.festivalStall)
        val good = sheet.goods.single { it.itemId == ItemIds.RUBY_RING }
        assertEquals("Have 1 · ≈ ${engine.festivalPool(ItemIds.RUBY_RING)} buyers today", good.have)
        assertEquals("Have 1 · ≈ 4 buyers today", good.have)
        val base = Catalog.item(ItemIds.RUBY_RING).basePrice
        assertTrue(sheet.selected == ItemIds.RUBY_RING || sheet.goods.size > 1)
        if (sheet.selected == ItemIds.RUBY_RING) {
            assertTrue(sheet.prices.getValue(Tier.FAIR).startsWith("≈ ₱"), sheet.prices.toString())
            assertEquals(
                "≈ ${com.creativegrpcx.cutetownlife.core.ui.pesos(base.toLong())}/pc",
                sheet.prices.getValue(Tier.FAIR),
            )
        }
    }

    @Test
    fun theGiftPickersMiningTabHoldsCraftedJewelry() = runTest {
        hold(ItemIds.JADE_CHARM)
        hold(ItemIds.FRIENDSHIP_BRACELET)
        val mining = assertNotNull(engine.giftPicker(player, "pilar", GiftTab.Mining, null))
        assertTrue(mining.cells.any { it.itemId == ItemIds.JADE_CHARM })
        val goods = assertNotNull(engine.giftPicker(player, "pilar", GiftTab.Goods, null))
        assertTrue(goods.cells.none { it.itemId == ItemIds.JADE_CHARM })
        assertTrue(goods.cells.any { it.itemId == ItemIds.FRIENDSHIP_BRACELET })
    }

    @Test
    fun theNightSummaryNamesACraftedPiece() {
        val lines =
            festivalSaleLines(listOf(StallSale("me", ItemIds.RUBY_RING, Tier.FAIR, 2, 1, 4_500, 200, festival = true)))
        assertEquals("Festival stall · Ruby ring · 1 of 2", lines.single().label)
    }

    private companion object {
        val ORE_ROW_DOOR = Tile(11, 0)
        val BY_THE_FORGE = Tile(1, 1)
        val BY_SLOT_0 = Tile(11, 4)
    }
}
