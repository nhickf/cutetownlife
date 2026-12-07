package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.data.NewGame
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Plot
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Storm
import com.creativegrpcx.cutetownlife.core.sim.StormStrength
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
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

/** Crop insurance on screen (CTL-847, D-205): the bank window's Insure tab and the payout in the night summary. */
@OptIn(ExperimentalCoroutinesApi::class)
class InsuranceViewModelTest {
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

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val player get() = fake.game.value!!.player

    private fun human(change: (Player) -> Player) {
        fake.update { s -> s.copy(players = s.players.map { if (it.human) change(it) else it }) }
    }

    /**
     * A farmer on [day] (default Rainy 1, Year 1: ₱180 a plot) at 09:00 with [plots] leased empty plots and [cash];
     * no storm is rolled.
     */
    private suspend fun farmer(day: Int = RAINY_1, plots: Int = 4, cash: Long = 3_000) {
        fake.newGame(1, NewGame(role = Role.FARMER))
        fake.update { s -> s.copy(date = GameDate(day), tunables = s.tunables.copy(stormTenthsPerSeason = emptyMap())) }
        human { it.copy(clock = Clock.at(9, 0), cash = cash, plots = List(plots) { Plot.Empty }) }
        game.sent.clear()
    }

    /** Into the cooperative, to the bank window, Shop, then the Insure tab. */
    private fun WorldViewModel.openInsure(): InsurePart {
        onAction(WorldAction.Moved(COOP_DOOR))
        onAction(WorldAction.Moved(AT_THE_BANK))
        onAction(WorldAction.Use)
        onAction(WorldAction.Shop)
        assertNotNull(ui.bank)
        onAction(WorldAction.ChooseBankTab(BankTab.Insure))
        val bank = assertNotNull(ui.bank)
        assertEquals(BankTab.Insure, bank.tab)
        assertNull(bank.money)
        assertNull(bank.loan)
        return assertNotNull(bank.insure)
    }

    @Test
    fun theTabsAreSaveWithdrawLoanInsure() {
        assertEquals(listOf("Save", "Withdraw", "Loan", "Insure"), BankTab.entries.map { it.label })
    }

    @Test
    fun theInsureTabShowsTheSeasonsPriceForThePlotsAndBuys() = runTest {
        farmer()
        val world = world()
        val insure = world.openInsure()
        assertEquals("Covers Rainy · Year 1", insure.season)
        assertEquals("₱180 a plot · 4 plots · ₱720", insure.price)
        assertEquals("Pays back half of what a storm takes from your field", insure.pays)
        assertEquals("Until Rainy 3", insure.buyBy)
        assertNull(insure.status)
        assertFalse(insure.insured)
        assertEquals("10 min · no stamina", insure.cost)
        assertEquals("Buy · ₱720", insure.button)
        assertTrue(insure.canBuy)

        world.onAction(WorldAction.BuyCropInsurance)

        assertEquals(listOf<Action>(Action.Talk("carmen"), Action.BuyCropInsurance), game.sent)
        assertEquals(2_280, player.cash)
        assertEquals(GameDate(RAINY_1), player.insuredSeason)
        assertEquals("Insured for Rainy. Paid ₱720.", world.ui.toast?.message)
        assertEquals(ToastType.Positive, world.ui.toast?.type)
        val bought = assertNotNull(world.ui.bank?.insure)
        assertTrue(bought.insured)
        assertEquals("Insured for this season", bought.status)
        assertEquals("Insured", bought.button)
        assertFalse(bought.canBuy)
    }

    @Test
    fun aTyphoonSeasonCostsMoreAPlot() = runTest {
        farmer(day = TYPHOON_2, plots = 3)
        val insure = world().openInsure()
        assertEquals("Covers Typhoon · Year 1", insure.season)
        assertEquals("₱700 a plot · 3 plots · ₱2,100", insure.price)
        assertEquals("Until Typhoon 3", insure.buyBy)
        assertTrue(insure.canBuy)
    }

    @Test
    fun onTheFourthDayItIsTooLate() = runTest {
        farmer(day = RAINY_1 + 3)
        val world = world()
        val insure = world.openInsure()
        assertEquals("Too late: crop insurance is sold on a season's first 3 days", insure.status)
        assertEquals("Until Rainy 3", insure.buyBy)
        assertFalse(insure.canBuy)
        assertEquals(3_000, player.cash)
    }

    @Test
    fun withoutTheCashTheEnginesRefusalShows() = runTest {
        farmer(cash = 500)
        val world = world()
        val insure = world.openInsure()
        assertEquals("You have ₱500 in cash; the premium is ₱720", insure.status)
        assertFalse(insure.canBuy)
    }

    @Test
    fun aCalmSeasonHasNoPolicy() = runTest {
        farmer(day = 1)
        val insure = world().openInsure()
        assertEquals("Covers Dry · Year 1", insure.season)
        assertNull(insure.price)
        assertNull(insure.buyBy)
        assertEquals("No storms expected this season", insure.status)
        assertFalse(insure.canBuy)
    }

    @Test
    fun noPlotsNothingToInsure() = runTest {
        farmer(plots = 0)
        val insure = world().openInsure()
        assertEquals("You lease no plots: there is no field to insure", insure.status)
        assertFalse(insure.canBuy)
    }

    @Test
    fun theNightAfterLandfallTheSummaryHasThePayoutLine() = runTest {
        farmer()
        val world = world()
        world.openInsure()
        world.onAction(WorldAction.BuyCropInsurance)
        world.onAction(WorldAction.CloseSheet)
        human {
            it.copy(plots = List(2) { Plot.Growing(ItemIds.TOMATO, 2, false, 10, 20, 0) })
        }
        fake.update { s -> s.copy(storms = listOf(Storm(StormStrength.TYPHOON, s.date.next(), s.date, 40))) }
        game.act(Action.Sleep)
        assertTrue(world.ui.landfall?.field.orEmpty().any { it.startsWith("Insurance pays ") })
        world.onAction(WorldAction.DismissNight)

        game.act(Action.Sleep)
        val paid = assertNotNull(fake.game.value!!.state.lastNight?.players?.single { it.playerId == player.id })
            .insurancePayout
        assertTrue(paid > 0)
        val line = world.ui.night?.moneyLines.orEmpty().single { it.label == "Insurance paid" }
        assertEquals(paid, line.amount)
        assertEquals("+${pesos(paid)}", line.amountText)
    }

    private companion object {
        val COOP_DOOR = Tile(9, 0)
        val AT_THE_BANK = Tile(5, 3)
        const val RAINY_1 = 29
        const val TYPHOON_2 = 58
    }
}
