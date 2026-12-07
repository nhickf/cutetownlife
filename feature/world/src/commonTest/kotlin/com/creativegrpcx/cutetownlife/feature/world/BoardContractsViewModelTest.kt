package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.data.NewGame
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Contract
import com.creativegrpcx.cutetownlife.core.sim.ContractNight
import com.creativegrpcx.cutetownlife.core.sim.OrderSide
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.contractFee
import com.creativegrpcx.cutetownlife.core.sim.reduce
import com.creativegrpcx.cutetownlife.core.sim.wholesaleMidPrice
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.ui.pesos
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

/** Supply contracts at the Village Hall board through the world screen, on the real engine (CTL-826). */
@OptIn(ExperimentalCoroutinesApi::class)
class BoardContractsViewModelTest {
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
    fun aNewFarmer() = runTest { fake.newGame(1, NewGame(role = Role.FARMER)) }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val WorldViewModel.tab get() = assertNotNull(ui.board?.contracts)
    private val player get() = fake.game.value!!.player
    private val state get() = fake.game.value!!.state
    private val vendor get() = state.players.first { !it.human && it.role == Role.VENDOR }.id

    private fun nameOf(id: String): String = state.players.first { it.id == id }.name

    /**
     * Neighbor [id] wakes, offers [kgPerDay] of [itemId] a night as [side] at the wholesale midpoint through the
     * engine, and goes back to bed. Returns the offer's id.
     */
    private fun neighborOffers(id: String, itemId: String, kgPerDay: Long, side: OrderSide = OrderSide.BUY): Int {
        var contractId = -1
        fake.update { s ->
            val awake = s.copy(
                players = s.players.map { if (it.id == id) it.copy(bedtime = null, cash = it.cash + 10_000) else it },
            )
            contractId = awake.nextContractId
            val price = awake.wholesaleMidPrice(id, itemId)
            val offer = Action.OfferContract(itemId, kgPerDay, price, days = 7, side = side, startsIn = 2)
            val offered = reduce(awake, PlayerAction(id, offer))
            assertNull(offered.rejection, "the neighbor's offer")
            reduce(offered.state, PlayerAction(id, Action.Sleep)).state
        }
        return contractId
    }

    /** Puts [contracts] in the world as they are. */
    private fun withContracts(vararg contracts: Contract) = fake.update { s ->
        s.copy(contracts = s.contracts + contracts, nextContractId = contracts.maxOf { it.id } + 1)
    }

    /** A contract the vendor offered and the human signed: the human delivers. */
    private fun delivering(id: Int, firstDay: Int) = Contract(
        id = id,
        offeredBy = vendor,
        side = OrderSide.BUY,
        itemId = ItemIds.TOMATO,
        kgPerDay = 6,
        price = 30,
        days = 7,
        startsIn = 1,
        offeredOn = 1,
        signedBy = player.id,
        firstDay = firstDay,
    )

    private fun WorldViewModel.openContracts(): ContractsTab {
        onAction(WorldAction.Moved(ORE_ROW_DOOR))
        onAction(WorldAction.Moved(BY_THE_BOARD))
        assertEquals(Verb.Board, ui.inReach?.verb)
        onAction(WorldAction.Use)
        onAction(WorldAction.ChooseBoardTab(BoardTab.Contracts))
        return tab
    }

    @Test
    fun signPartLeavesTheRestOpen() = runTest {
        val id = neighborOffers(vendor, ItemIds.TOMATO, kgPerDay = 10)
        val world = world()
        val card = world.openContracts().offers.single()
        val price = state.contracts.single().price
        assertEquals("Wants 10 kg tomato a night", card.title)
        assertEquals("${nameOf(vendor)} · open", card.who)
        assertEquals("A short delivery pays 20% of what's missing.", card.penalty)
        assertEquals(2L to 10L, card.min to card.max, "parts from contractMinPartKg to the offer")
        assertEquals(10, card.amount)
        assertEquals("Sign · 10 kg a night", card.button)
        assertEquals("Fee ${pesos(state.tunables.contractFee(10, price, 7))} (3%), paid by ${nameOf(vendor)}", card.fee)

        world.onAction(WorldAction.SetContractPart(id, 4))
        val part = world.tab.offers.single()
        assertEquals("Sign part · 4 kg a night", part.button)
        assertEquals("The other 6 kg tomato a night stay open.", part.part)
        assertEquals("Fee ${pesos(state.tunables.contractFee(4, price, 7))} (3%), paid by ${nameOf(vendor)}", part.fee)

        world.onAction(WorldAction.SignContract(id))

        assertEquals(listOf<Action>(Action.AcceptContract(id, 4)), game.sent)
        val (rest, signed) = state.contracts.partition { !it.signed }
        assertEquals(6L, rest.single().kgPerDay, "the rest stays open under its id")
        assertEquals(id, rest.single().id)
        assertEquals(player.id to 4L, signed.single().signedBy to signed.single().kgPerDay)
        assertEquals(ToastType.Positive, world.ui.toast?.type)
        assertEquals("Wants 6 kg tomato a night", world.tab.offers.single().title)
        assertEquals(6, world.tab.offers.single().amount, "the stepper starts over at the whole offer")
    }

    @Test
    fun signAllSendsTheWholeOffer() = runTest {
        val id = neighborOffers(vendor, ItemIds.TOMATO, kgPerDay = 3)
        val world = world()
        world.openContracts()
        world.onAction(WorldAction.SetContractPart(id, 99))
        assertEquals(3, world.tab.offers.single().amount, "the stepper stops at the offer")

        world.onAction(WorldAction.SignContract(id))

        assertEquals(listOf<Action>(Action.AcceptContract(id, null)), game.sent)
        assertTrue(state.contracts.single().signed)
        assertEquals(NO_CONTRACT_OFFERS, world.tab.empty)
        world.onAction(WorldAction.ChooseBoardTab(BoardTab.Mine))
        val mine = assertNotNull(world.ui.board).myContracts.single()
        assertEquals(
            "Delivering 3 kg tomato a night to ${nameOf(vendor)} at ${pesos(state.contracts[0].price)}/kg",
            mine.title,
        )
        assertTrue(mine.cancelEnabled)
    }

    @Test
    fun cancelOnlyBeforeTheFirstDelivery() = runTest {
        val day = state.date.day
        withContracts(delivering(id = 1, firstDay = day + 2), delivering(id = 2, firstDay = day))
        val world = world()
        world.openContracts()
        world.onAction(WorldAction.ChooseBoardTab(BoardTab.Mine))
        val (later, started) = assertNotNull(world.ui.board).myContracts
        assertTrue(later.cancelEnabled)
        assertNull(later.tonight, "no delivery tonight")
        assertFalse(started.cancelEnabled)
        assertTrue(started.cancelWhy!!.startsWith("Deliveries have started"))
        assertEquals("Tonight: 6 kg tomato · you have ${player.inventory.count(ItemIds.TOMATO)}", started.tonight)

        world.onAction(WorldAction.CancelBoardContract(2))
        assertTrue(game.sent.isEmpty(), "a started contract can't be cancelled")
        assertEquals(ToastType.Warning, world.ui.toast?.type)

        world.onAction(WorldAction.CancelBoardContract(1))
        assertEquals(listOf<Action>(Action.CancelContract(1)), game.sent)
        assertEquals(listOf(2), state.contracts.map { it.id })
        assertEquals("Contract cancelled. A fee paid stays with the Village Fund.", world.ui.toast?.message)
    }

    @Test
    fun theSlotLimitStopsSigningAndOffering() = runTest {
        val day = state.date.day
        val offer = neighborOffers(vendor, ItemIds.TOMATO, kgPerDay = 6)
        withContracts(*(10..12).map { delivering(it, firstDay = day + 3) }.toTypedArray())
        val world = world()
        val tab = world.openContracts()
        val card = tab.offers.single { it.contractId == offer }
        assertFalse(card.enabled)
        assertEquals("You have 3 contracts to deliver: the most.", card.why)
        assertEquals("Your contracts: 0 of 3 as the buyer · 3 of 3 to deliver", tab.slots)
        assertTrue(tab.offerEnabled, "the buyer's side has room")

        world.onAction(WorldAction.OpenContractForm(true))
        world.onAction(WorldAction.ChangeOffer(world.tab.form!!.form.copy(side = OrderSide.SELL)))
        val form = assertNotNull(world.tab.form)
        assertFalse(form.enabled)
        assertEquals("Full · 3 contracts to deliver", form.button)
        world.onAction(WorldAction.OfferBoardContract)
        world.onAction(WorldAction.OpenContractForm(false))
        world.onAction(WorldAction.SignContract(offer))
        assertTrue(game.sent.isEmpty())

        // The buyer's side full too: the tab's button says so.
        withContracts(
            *(20..22).map { delivering(it, firstDay = day + 3).copy(offeredBy = player.id, signedBy = vendor) }
                .toTypedArray(),
        )
        assertFalse(world.tab.offerEnabled)
        assertEquals("Contracts full · 3 of 3 each side", world.tab.offerButton)
    }

    @Test
    fun theOfferFormKeepsToTheBandsAndOffers() = runTest {
        val world = world()
        world.openContracts()
        world.onAction(WorldAction.OpenContractForm(true))
        val first = assertNotNull(world.tab.form)
        world.onAction(WorldAction.ChangeOffer(first.form.copy(itemId = ItemIds.TOMATO, price = null)))
        val form = assertNotNull(world.tab.form)
        val mid = state.wholesaleMidPrice(player.id, ItemIds.TOMATO)
        assertEquals(mid, form.price, "the price starts at the midpoint")
        assertEquals(OrderSide.BUY, form.form.side)
        assertEquals(7 to 28, form.minNights to form.maxNights)
        assertEquals(28, form.maxStartsIn)

        world.onAction(
            WorldAction.ChangeOffer(form.form.copy(price = 1_000_000, nights = 99, startsIn = 0, kgPerDay = 0)),
        )
        val high = assertNotNull(world.tab.form)
        assertEquals(high.maxPrice, high.price)
        assertEquals(mid * 2, high.maxPrice, "200% of the midpoint")
        assertEquals(28, high.nights)
        assertEquals(1, high.startsIn)
        assertEquals(1, high.kgPerDay)
        world.onAction(WorldAction.ChangeOffer(high.form.copy(price = 1, nights = 1, kgPerDay = 4, startsIn = 3)))
        val low = assertNotNull(world.tab.form)
        assertEquals(low.minPrice, low.price)
        assertEquals((mid * 50 + 99) / 100, low.minPrice, "50% of the midpoint")
        assertEquals(7, low.nights)
        assertEquals(
            "Fee ${pesos(state.tunables.contractFee(4, low.price, 7))} (3%) when it is signed, paid by you",
            low.fee,
        )

        world.onAction(WorldAction.OfferBoardContract)

        assertEquals(
            listOf<Action>(
                Action.OfferContract(ItemIds.TOMATO, 4, low.price, 7, to = null, side = OrderSide.BUY, startsIn = 3),
            ),
            game.sent,
        )
        val board = assertNotNull(world.ui.board)
        assertEquals(BoardTab.Mine, board.tab)
        assertEquals(
            "Offered: you buy 4 kg tomato a night at ${pesos(low.price)}/kg",
            board.myContracts.single().title,
        )
        assertTrue(board.myContracts.single().cancelEnabled)
    }

    @Test
    fun theNightSummaryNamesEachContractsDelivery() {
        val lines = contractLines(
            listOf(
                ContractNight(1, ItemIds.TOMATO, seller = true, units = 6, pesos = 180, missing = 2, penalty = 12),
                ContractNight(2, ItemIds.CABBAGE, seller = false, units = 4, pesos = 100, missing = 1, penalty = 5),
            ),
        )
        assertEquals(
            listOf(
                SummaryLine("Contract: delivered 6 kg tomato", 180, LineKind.Income),
                SummaryLine("Contract: short 2 kg tomato · penalty", -12, LineKind.Cost),
                SummaryLine("Contract: received 4 kg cabbage", -100, LineKind.Cost),
                SummaryLine("Contract: short 1 kg cabbage · penalty to you", 5, LineKind.Income),
            ),
            lines,
        )
    }

    private companion object {
        val ORE_ROW_DOOR = Tile(11, 0)
        val BY_THE_BOARD = Tile(11, 2)
    }
}
