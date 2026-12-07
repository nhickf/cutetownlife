package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Inventory
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Stall
import com.creativegrpcx.cutetownlife.core.sim.Tier
import com.creativegrpcx.cutetownlife.core.sim.WakeChoice
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.healerFee
import com.creativegrpcx.cutetownlife.core.sim.maxStamina
import com.creativegrpcx.cutetownlife.core.sim.money
import com.creativegrpcx.cutetownlife.core.sim.netWorth
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.ui.pesos
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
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

/** The night summary, the pass-out screen and the morning card on the real engine (CTL-605). */
@OptIn(ExperimentalCoroutinesApi::class)
class NightViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    private val game = FakeGameRepository()

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val player get() = game.game.value!!.player

    private fun human(change: (Player) -> Player) = game.update { s ->
        s.copy(players = s.players.map { if (it.human) change(it) else it })
    }

    private fun NightSheet.sum(): Long = moneyLines.sumOf { checkNotNull(it.amount) }

    @Test
    fun aDayWithSalesAndASpoiledItemAddsUpToTheCashChange() = runTest {
        val world = world()
        game.act(Action.Sleep)
        world.onAction(WorldAction.DismissNight)
        world.onAction(WorldAction.DismissMorning)
        assertEquals(GameDate(2), game.game.value!!.state.date)

        // Day 2: a stall with tomatoes, and chicken meat from day 1 that spoils tonight (2 days on the shelf).
        human {
            it.copy(
                stall = Stall(),
                inventory = Inventory.of(ItemIds.TOMATO to 30L, on = GameDate(2))
                    .add(ItemIds.CHICKEN_MEAT, 3L, GameDate(1)),
            )
        }
        val cashBefore = player.cash
        val moneyBefore = player.money
        assertTrue(game.act(Action.StockStall(ItemIds.TOMATO, 20, Tier.FAIR))!!.accepted)
        assertTrue(game.act(Action.BuyWholesale(ItemIds.CABBAGE, 2))!!.accepted)
        game.act(Action.Sleep)

        val sheet = assertNotNull(world.ui.night)
        assertEquals("Dry 2 is done", sheet.title)
        val sale = sheet.stall.first()
        assertTrue(sale.label.startsWith("Tomato · Fair · "), sale.label)
        assertEquals(LineKind.Income, sale.kind)
        assertTrue(sheet.stall.any { it.label == "Rent" && it.kind == LineKind.Cost }, "${sheet.stall}")
        assertTrue(sheet.today.any { it.label == "Bought at the market" && it.amount!! < 0 }, "${sheet.today}")
        assertEquals(
            SummaryLine("3 kg chicken meat spoiled", kind = LineKind.Danger),
            sheet.goods.single { it.kind == LineKind.Danger },
        )
        assertTrue(sheet.growth.any { it.label.startsWith("Business +") }, "selling earns Business XP: ${sheet.growth}")

        // The lines add up to the total, and the total is the day's change in cash (no savings, no debt here).
        assertEquals(sheet.total.amount, sheet.sum())
        assertEquals(player.money - moneyBefore, sheet.total.amount)
        assertEquals(player.cash - cashBefore, sheet.total.amount)
        assertEquals(SummaryLine("Cash now", player.cash, LineKind.Total), sheet.cashNow)
        assertNull(sheet.owed)
        assertEquals("Wake at 05:00 with full stamina", sheet.wake)
        assertTrue(sheet.tomorrow.startsWith("Dry 3 · Wed · "), sheet.tomorrow)

        // Sleep on the summary: the morning card, which the first step puts away.
        world.onAction(WorldAction.DismissNight)
        val morning = assertNotNull(world.ui.morning)
        assertEquals("Dry 3 · Wed", morning.title)
        assertNull(morning.season)
        assertTrue(morning.today.size <= MORNING_LINES)
        assertEquals("Dry 3 · Wed", world.ui.hud?.date)
        world.onAction(WorldAction.Moved(Tile(2, 3)))
        assertNull(world.ui.morning)
    }

    @Test
    fun aPassOutNightShowsTheEnginesHealerFee() = runTest {
        val world = world()
        // Worth more than the floor: 1% of net worth is the fee.
        human { it.copy(cash = 40_000) }
        game.act(Action.Wait(Clock.at(1, 30).minutes))
        assertEquals("Bed by 02:00 or you pass out", world.ui.toast?.message, "at 01:30")
        assertEquals(ToastType.Warning, world.ui.toast?.type)
        world.onAction(WorldAction.ToastShown)
        game.act(Action.Wait(29))
        world.walkEast(6, row = 4)
        assertEquals(GameDate(2), game.game.value!!.state.date)

        val sheet = assertNotNull(world.ui.night)
        assertEquals("You passed out. Choose how to wake.", sheet.wake)
        assertEquals(sheet.total.amount, sheet.sum())
        val wake = assertNotNull(world.ui.wake)
        val running = game.game.value!!
        val fee = running.state.tunables.healerFee(running.state.netWorth(running.playerId))
        assertTrue(fee > running.state.tunables.healerMinFee, "above the floor: $fee")
        assertEquals(pesos(fee), wake.healerFee)
        assertTrue(wake.canAfford)

        val cash = player.cash
        world.onAction(WorldAction.ChooseWake(WakeChoice.HEALER))
        assertNull(world.ui.wake)
        assertEquals(cash - fee, player.cash, "the fee shown is the fee charged")
        assertEquals(90, player.stamina)
    }

    @Test
    fun bedAfterMidnightAsksFirstAndWakesWithLess() = runTest {
        val world = world()
        game.act(Action.Wait(Clock.at(0, 30).minutes))
        // In the house, beside the bed.
        world.walkEast(5)
        world.onAction(WorldAction.Moved(Tile(4, 4)))
        world.onAction(WorldAction.Moved(Tile(5, 3)))
        assertEquals(Verb.Sleep, world.ui.inReach?.verb)

        world.onAction(WorldAction.Use)
        val notice = assertNotNull(world.ui.lateSleep)
        assertEquals("It's past midnight, so you wake at 05:00 with 90 stamina instead of 100.", notice.message)
        world.onAction(WorldAction.ConfirmLateSleep(sleep = false))
        assertNull(world.ui.lateSleep)
        assertEquals(GameDate(1), game.game.value!!.state.date, "Not yet: still up")

        world.onAction(WorldAction.Use)
        world.onAction(WorldAction.ConfirmLateSleep(sleep = true))
        assertEquals(GameDate(2), game.game.value!!.state.date)
        assertEquals("Wake at 05:00 with 90 stamina", world.ui.night?.wake)
        assertEquals(90, player.stamina)
    }

    @Test
    fun bedBefore18AsksFirstAndFrom18SleepsAtOnce() = runTest {
        val world = world()
        // In the house, beside the bed, at 17:59.
        world.walkEast(5)
        world.onAction(WorldAction.Moved(Tile(4, 4)))
        world.onAction(WorldAction.Moved(Tile(5, 3)))
        game.act(Action.Wait(Clock.at(17, 59).minutes - player.clock.minutes))
        assertEquals(Verb.Sleep, world.ui.inReach?.verb)

        world.onAction(WorldAction.Use)
        val ask = assertNotNull(world.ui.lateSleep, "before 18:00 the bed asks first")
        assertEquals("Sleep now?", ask.title)
        assertEquals("The rest of the day is skipped.", ask.message)
        world.onAction(WorldAction.ConfirmLateSleep(sleep = false))
        assertNull(world.ui.lateSleep)
        assertEquals(GameDate(1), game.game.value!!.state.date, "Not yet: the day goes on")
        assertEquals(Clock.at(17, 59), player.clock, "Not yet costs no time")

        // Sleep: the night, and a full night's stamina (not the late-sleep wake).
        world.onAction(WorldAction.Use)
        world.onAction(WorldAction.ConfirmLateSleep(sleep = true))
        assertEquals(GameDate(2), game.game.value!!.state.date)
        assertNotNull(world.ui.night)
        assertEquals(player.maxStamina(game.game.value!!.state.tunables), player.stamina)
        world.onAction(WorldAction.DismissNight)
        if (world.ui.landfall != null) world.onAction(WorldAction.DismissLandfall)
        world.onAction(WorldAction.DismissMorning)

        // At 18:00 sharp the bed sleeps at once, as before.
        world.onAction(WorldAction.Moved(Tile(5, 4)))
        world.onAction(WorldAction.Moved(Tile(5, 3)))
        game.act(Action.Wait(SLEEP_AT_DOOR_FROM.minutes - player.clock.minutes))
        assertEquals(Verb.Sleep, world.ui.inReach?.verb)
        world.onAction(WorldAction.Use)
        assertNull(world.ui.lateSleep, "from 18:00 no question")
        assertEquals(GameDate(3), game.game.value!!.state.date)
    }

    @Test
    fun sleepAsksOnBothSidesOfTheEvening() {
        assertTrue(sleepAsks(Clock.at(5, 0)))
        assertTrue(sleepAsks(Clock.at(12, 0)))
        assertTrue(sleepAsks(Clock.at(17, 59)))
        assertEquals(false, sleepAsks(Clock.at(18, 0)))
        assertEquals(false, sleepAsks(Clock.at(23, 59)))
        assertTrue(sleepAsks(Clock.at(0, 0)), "after midnight: the late-sleep notice")
        assertTrue(sleepAsks(Clock.at(1, 30)))
    }

    @Test
    fun aSeasonsFirstDayGetsTheSeasonCard() = runTest {
        val world = world()
        repeat(GameDate.DAYS_PER_SEASON) { game.act(Action.Sleep) }
        assertEquals(GameDate(29), game.game.value!!.state.date)
        val card = assertNotNull(world.ui.morning)
        assertEquals("Rainy season", card.title)
        val season = assertNotNull(card.season)
        assertEquals("Year 1 · day 1 of 28", season.subtitle)
        assertTrue(season.lastSeason.single().startsWith("Earned ₱"))
        assertTrue("Land tax and permits were paid last night" in season.notes, "${season.notes}")
        assertEquals("Rainy 1 · Mon", world.ui.hud?.date)
    }

    /** Walks [tiles] tiles east along [row] from column 1 (the start is (1, 2); the house door is at (6, 2)). */
    private fun WorldViewModel.walkEast(tiles: Int, row: Int = 2) {
        for (x in 2..1 + tiles) onAction(WorldAction.Moved(Tile(x, row)))
    }
}
