package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.data.NewGame
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.shopPrice
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.ui.pesos
import kotlin.math.floor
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

/** Using what you mine through the world screen, on the real engine (CTL-806, D-1104). */
@OptIn(ExperimentalCoroutinesApi::class)
class OreViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    /** The fake repository, recording every action the screen sends the engine. */
    private class Recording(private val fake: FakeGameRepository) : GameRepository by fake {
        val sent = mutableListOf<Action>()

        override suspend fun act(action: Action): Outcome? {
            // Today's auto-claim (CTL-880) is not what these tests send.
            if (action !is Action.ClaimDailyGoal) sent += action
            return fake.act(action)
        }
    }

    private val fake = FakeGameRepository()
    private val game = Recording(fake)

    @BeforeTest
    fun aNewWorker() = runTest {
        fake.newGame(1, NewGame(role = Role.WORKER))
        fake.update {
            it.copy(players = it.players.map { p -> if (p.human) p.copy(stamina = 500, cash = 1_000) else p })
        }
    }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val player get() = fake.game.value!!.player
    private val world get() = fake.game.value!!.state

    /** Puts [count] of [itemId] in the human's bag. */
    private fun give(itemId: String, count: Long) = fake.update { s ->
        s.copy(
            players = s.players.map {
                if (it.human) it.copy(inventory = it.inventory.add(itemId, count, s.date)) else it
            },
        )
    }

    private suspend fun at(clock: Clock) {
        game.act(Action.Wait(clock.minutes - player.clock.minutes))
        game.sent.clear()
    }

    /** Through the test village's door to the ore row, then beside [tile]'s place, its sheet open. */
    private fun WorldViewModel.openAt(tile: Tile, verb: Verb) {
        onAction(WorldAction.Moved(ORE_ROW_DOOR))
        assertEquals("ore-row", ui.map?.id)
        onAction(WorldAction.Moved(tile))
        assertEquals(verb, ui.inReach?.verb)
        assertNull(ui.inReach?.blocked)
        onAction(WorldAction.Use)
    }

    @Test
    fun anOrderLeftOvernightComesBackAsBars() = runTest {
        give(ItemIds.COPPER_ORE, 9)
        give(ItemIds.COAL, 2)
        at(Clock.at(9, 0))
        val world = world()
        world.openAt(BY_THE_FORGE, Verb.Smelt)

        val sheet = assertNotNull(world.ui.smelt)
        assertEquals("Ramon smelts overnight: 4 ore and 1 coal make a bar. ₱30 a bar.", sheet.intro)
        val row = sheet.rows.single()
        assertEquals("Copper ore 9 → 2 bars", row.line)
        assertEquals("Smelt 2 · ₱60", row.button)
        assertTrue(row.enabled)
        assertNull(sheet.furnace)

        // Leaving the ore: the engine takes 8 ore, 2 coal and ₱60 now; the bars are in the furnace tonight.
        world.onAction(WorldAction.SmeltOre(ItemIds.COPPER_ORE))
        assertEquals(Action.Smelt(ItemIds.COPPER_ORE, 2), game.sent.last())
        assertEquals(1, player.inventory.count(ItemIds.COPPER_ORE))
        assertEquals(0, player.inventory.count(ItemIds.COAL))
        assertEquals(940, player.cash)
        assertEquals(0, player.inventory.count(ItemIds.COPPER_BAR))
        assertTrue(world.ui.smelt?.furnace.orEmpty().startsWith("In the furnace: 2 copper bars."))
        assertEquals(ToastType.Positive, world.ui.toast?.type)
        // One ore left: not enough for a bar, and the row says why.
        val left = world.ui.smelt?.rows?.single()
        assertEquals("Copper ore 1 (need 4)", left?.line)
        assertFalse(left?.enabled ?: true)

        // The night: the bars come back in the bag, and the morning card says so first.
        game.act(Action.Sleep)
        assertEquals(2, player.inventory.count(ItemIds.COPPER_BAR))
        assertTrue(player.mining.smelting.isEmpty())
        assertEquals("Ramon's bars are ready: 2 copper bars, in your bag", world.ui.morning?.today?.first())
    }

    @Test
    fun theForgeIsClosedWhileRamonIsAtLunch() = runTest {
        // CTL-878: Ramon eats at the eatery 12:00-13:00; the forge works only while he stands at it.
        at(Clock.at(12, 30))
        val world = world()
        world.onAction(WorldAction.Moved(ORE_ROW_DOOR))
        world.onAction(WorldAction.Moved(BY_THE_FORGE))
        assertEquals(Verb.Smelt, world.ui.inReach?.verb)
        assertEquals(Blocked("Closed", "Ramon is at the eatery until 13:00."), world.ui.inReach?.blocked)
        at(Clock.at(13, 5))
        assertNull(world.ui.inReach?.blocked, "back at the forge")
    }

    @Test
    fun withoutCoalTheSmeltRowSaysWhy() = runTest {
        give(ItemIds.IRON_ORE, 4)
        at(Clock.at(9, 0))
        val world = world()
        world.openAt(BY_THE_FORGE, Verb.Smelt)
        val row = assertNotNull(world.ui.smelt).rows.single()
        assertEquals("Iron ore 4 → 1 bar", row.line)
        assertFalse(row.enabled)
        assertEquals("No coal: a bar takes 1 kg.", row.why)
        world.onAction(WorldAction.SmeltOre(ItemIds.IRON_ORE))
        assertTrue(game.sent.none { it is Action.Smelt })
        assertEquals("No coal: a bar takes 1 kg.", world.ui.toast?.message)
    }

    @Test
    fun aSaleTheFundCantPayIsRefusedAndSaysWhy() = runTest {
        give(ItemIds.STONE, 50)
        fake.update { it.copy(villageFund = 100) }
        at(Clock.at(9, 0))
        val world = world()
        world.openAt(BY_THE_FUND, Verb.Fund)

        val sheet = assertNotNull(world.ui.fund)
        assertEquals(FundTab.Sell, sheet.tab)
        assertEquals("In the fund now ₱100", sheet.inFund)
        val row = sheet.rows.single()
        assertEquals("₱5/kg", row.price)
        assertEquals("Sell all · ₱250", row.button)
        assertFalse(row.enabled)
        assertEquals("The fund has ₱100: it can't pay ₱250 for it.", row.why)

        // Sent anyway, the engine refuses: the toast says why and nothing changes hands.
        world.onAction(WorldAction.SellOre(OreBuyer.Fund, ItemIds.STONE))
        assertEquals(Action.SellToFund(ItemIds.STONE, 50), game.sent.last())
        assertEquals("The Village Fund has only ₱100; that sale needs ₱250.", world.ui.toast?.message)
        assertEquals(ToastType.Warning, world.ui.toast?.type)
        assertEquals(50, player.inventory.count(ItemIds.STONE))
        assertEquals(1_000, player.cash)
        assertEquals(100, this@OreViewModelTest.world.villageFund)

        // A fund that can pay buys it all, out of its own pesos.
        fake.update { it.copy(villageFund = 1_000) }
        assertTrue(world.ui.fund?.rows?.single()?.enabled == true)
        world.onAction(WorldAction.SellOre(OreBuyer.Fund, ItemIds.STONE))
        assertEquals(0, player.inventory.count(ItemIds.STONE))
        assertEquals(1_250, player.cash)
        assertEquals(750, this@OreViewModelTest.world.villageFund)
        assertEquals("Sold 50 kg stone to the Village Fund for ₱250.", world.ui.toast?.message)
    }

    @Test
    fun theFundsDonateTabWithoutAProjectSaysSo() = runTest {
        at(Clock.at(9, 0))
        val world = world()
        world.openAt(BY_THE_FUND, Verb.Fund)
        world.onAction(WorldAction.ChooseFundTab(FundTab.Donate))
        val sheet = assertNotNull(world.ui.fund)
        assertEquals(FundTab.Donate, sheet.tab)
        assertNull(sheet.donate.card)
        assertEquals(NO_PROJECT_LINE, sheet.donate.empty)
        assertFalse(sheet.donate.enabled)
        assertEquals("No project", sheet.donate.why)
        assertTrue(sheet.donate.note.contains("plaque"))
    }

    @Test
    fun theJunkshopBuysOreAtTheEnginesPrice() = runTest {
        give(ItemIds.COPPER_ORE, 3)
        give(ItemIds.SILVER_ORE, 2)
        at(Clock.at(9, 0))
        val world = world()
        world.openAt(BY_THE_JUNKSHOP, Verb.Sell)

        val sheet = assertNotNull(world.ui.junkshop)
        val t = this@OreViewModelTest.world.tunables
        val copper = floor(t.shopPrice(ItemIds.COPPER_ORE) * 3 + 0.5).toLong()
        assertEquals(listOf(ItemIds.COPPER_ORE, ItemIds.SILVER_ORE), sheet.rows.map { it.itemId })
        assertEquals("Sell all · ${pesos(copper)}", sheet.rows.first().button)
        assertTrue(sheet.note.startsWith("Joel pays 60% for silver ore"))

        world.onAction(WorldAction.SellOre(OreBuyer.Junkshop, ItemIds.COPPER_ORE))
        assertEquals(Action.SellToJunkshop(ItemIds.COPPER_ORE, 3), game.sent.last())
        assertEquals(1_000 + copper, player.cash)
        assertEquals(listOf(ItemIds.SILVER_ORE), world.ui.junkshop?.rows?.map { it.itemId })
    }

    @Test
    fun theJunkshopIsClosedBeforeEight() = runTest {
        at(Clock.at(7, 0))
        val world = world()
        world.onAction(WorldAction.Moved(ORE_ROW_DOOR))
        world.onAction(WorldAction.Moved(BY_THE_JUNKSHOP))
        assertEquals("Closed", world.ui.inReach?.blocked?.label)
        world.onAction(WorldAction.Use)
        assertNull(world.ui.junkshop)
        assertEquals(ToastType.Warning, world.ui.toast?.type)
    }

    @Test
    fun theHardwareStoresSellTabBuysStone() = runTest {
        give(ItemIds.STONE, 20)
        at(Clock.at(9, 0))
        val world = world()
        world.onAction(WorldAction.Moved(Tile(4, 0)))
        assertEquals("hardware-store", world.ui.map?.id)
        world.onAction(WorldAction.Use)
        world.onAction(WorldAction.Shop)
        world.onAction(WorldAction.ChooseStoreTab(StoreTab.Sell))
        val sheet = assertNotNull(world.ui.store)
        assertTrue(sheet.rows.isEmpty())
        val row = sheet.sell.single()
        assertEquals(ItemIds.STONE, row.itemId)
        assertEquals("Have 20 kg", row.have)

        val paid = floor(this@OreViewModelTest.world.tunables.shopPrice(ItemIds.STONE) * 20 + 0.5).toLong()
        world.onAction(WorldAction.SellOre(OreBuyer.Hardware, ItemIds.STONE))
        assertEquals(Action.SellToHardware(ItemIds.STONE, 20), game.sent.last())
        assertEquals(1_000 + paid, player.cash)
        assertTrue(world.ui.store?.sell.orEmpty().isEmpty())
        assertNotNull(world.ui.store?.sellEmpty)
    }

    private companion object {
        val ORE_ROW_DOOR = Tile(11, 0)
        val BY_THE_FORGE = Tile(1, 1)
        val BY_THE_JUNKSHOP = Tile(5, 1)
        val BY_THE_FUND = Tile(9, 1)
    }
}
