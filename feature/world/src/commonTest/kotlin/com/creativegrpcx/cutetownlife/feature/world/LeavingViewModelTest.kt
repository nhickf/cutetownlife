package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.Connection
import com.creativegrpcx.cutetownlife.core.data.PlayerToday
import com.creativegrpcx.cutetownlife.core.data.ServerInfo
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.BoardTrade
import com.creativegrpcx.cutetownlife.core.sim.HelperNight
import com.creativegrpcx.cutetownlife.core.sim.Helpers
import com.creativegrpcx.cutetownlife.core.sim.HelpersStopped
import com.creativegrpcx.cutetownlife.core.sim.OrderSide
import com.creativegrpcx.cutetownlife.core.sim.PlayerNight
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.helperWages
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.ui.dayLabel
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

/** Leaving with helpers, and while you were away (CTL-990, D-1003). */
@OptIn(ExperimentalCoroutinesApi::class)
class LeavingViewModelTest {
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
    private val running get() = game.game.value!!
    private val me get() = running.player

    /** A guest on someone's server: this device's player has a device id. */
    private fun guest(youAreHost: Boolean = false, awayNights: List<PlayerNight> = emptyList()) {
        game.update { s -> s.copy(players = s.players.map { if (it.human) it.copy(deviceId = "d-me") else it }) }
        game.updateServer {
            ServerInfo(
                worldId = "w",
                worldName = "Sampaguita",
                hostName = "Nhick",
                youAreHost = youAreHost,
                players = emptyList(),
                dayWaitsFor = emptyList(),
                timerEndsAt = null,
                connection = Connection.Connected,
                awayNights = awayNights,
            )
        }
    }

    // ---- Leave game ----

    @Test
    fun leaveGameIsOnlyForAGuest() = runTest {
        val world = world()
        world.onAction(WorldAction.OpenPause)
        assertFalse(assertNotNull(world.ui.pause).leaveGame, "offline: no Leave game")
        guest(youAreHost = true)
        assertFalse(assertNotNull(world.ui.pause).leaveGame, "the host has Stop hosting")
        guest()
        assertTrue(assertNotNull(world.ui.pause).leaveGame)
    }

    @Test
    fun theSheetPricesEachHelperAndTotalsWhatTheWalletPaysFor() = runTest {
        val world = world()
        guest()
        world.onAction(WorldAction.OpenPause)
        world.onAction(WorldAction.OpenLeaveGame)
        val sheet = assertNotNull(world.ui.pause?.leave)
        assertEquals(
            "Your house, stall and goods stay in ${running.villageName}. Who looks after things while you're away?",
            sheet.intro,
        )
        assertEquals(listOf("Farmhand", "Animal keeper", "Stall keeper"), sheet.rows.map { it.title })
        assertEquals(listOf("₱120 a day", "₱100 a day", "₱150 a day + 5%"), sheet.rows.map { it.price })
        // A farmer starts with plots, no animals and no stall: the farmhand is ticked.
        assertEquals(listOf(true, false, false), sheet.rows.map { it.ticked })
        assertEquals("Helpers: ₱120 a day", sheet.total)
        assertEquals("Wallet ${pesos(me.cash)} · pays for ${me.cash / 120} days", sheet.wallet)

        world.onAction(WorldAction.ToggleHelper(HelperKind.ANIMAL_KEEPER))
        world.onAction(WorldAction.ToggleHelper(HelperKind.STALL_KEEPER))
        val all = assertNotNull(world.ui.pause?.leave)
        val wages = running.state.helperWages(Helpers(true, true, true))
        assertEquals(370L, wages)
        assertEquals("Helpers: ₱370 a day", all.total)
        assertEquals("Wallet ${pesos(me.cash)} · pays for ${me.cash / wages} days", all.wallet)

        listOf(HelperKind.FARMHAND, HelperKind.ANIMAL_KEEPER, HelperKind.STALL_KEEPER).forEach {
            world.onAction(WorldAction.ToggleHelper(it))
        }
        val none = assertNotNull(world.ui.pause?.leave)
        assertEquals("No helpers: things wait for you.", none.total)
        assertEquals("Wallet ${pesos(me.cash)}", none.wallet)

        // Back goes to the menu first.
        world.onAction(WorldAction.Back)
        assertNull(world.ui.pause?.leave)
        assertNotNull(world.ui.pause)
    }

    @Test
    fun leaveHiresTheHelpersThenGoesAwayThenTheTitle() = runTest {
        val world = world()
        guest()
        world.onAction(WorldAction.OpenPause)
        world.onAction(WorldAction.OpenLeaveGame)
        world.onAction(WorldAction.ToggleHelper(HelperKind.STALL_KEEPER))
        world.onAction(WorldAction.ConfirmLeave)
        assertEquals(
            listOf(Action.HireHelpers(true, false, true), Action.SetAway("d-me", true)),
            game.acted.takeLast(2),
        )
        assertEquals(1, game.closes)
        assertTrue(world.ui.left)
    }

    @Test
    fun aLeaveTheHostRefusesKeepsTheGameAndSaysSo() = runTest {
        val world = world()
        guest()
        world.onAction(WorldAction.OpenPause)
        world.onAction(WorldAction.OpenLeaveGame)
        game.refuseWith = Rejection.NoSuchDevice("d-me")
        world.onAction(WorldAction.ConfirmLeave)
        assertEquals(0, game.closes)
        assertFalse(world.ui.left)
        assertEquals(LEAVE_FAILED, world.ui.toast?.message)
        val sheet = assertNotNull(world.ui.pause?.leave)
        assertFalse(sheet.leaving, "Leave can be tried again")
    }

    // ---- While you were away ----

    private fun night(awayDay: Int, helpers: HelperNight? = HelperNight(awayDay)) =
        PlayerNight(playerId = "p1", sales = emptyList(), rent = 0, spoiled = emptyMap(), helpers = helpers)

    @Test
    fun threeNightsAwayShowWhatTheHelpersDidAndTheirWages() = runTest {
        val world = world()
        game.update { it.copy(date = GameDate(10)) }
        assertNull(world.ui.awayCard, "offline: none")
        val nights = listOf(
            night(1, HelperNight(1, watered = 6, fed = 2, eggs = 2, wages = 220)),
            night(2, HelperNight(2, watered = 6, harvested = mapOf(ItemIds.TOMATO to 12L), wages = 220)),
            night(3, HelperNight(3, stopped = HelpersStopped.NO_MONEY)).copy(
                boardTrades = listOf(BoardTrade(1, OrderSide.SELL, ItemIds.TOMATO, 20, 900, "p9", posted = true)),
            ),
        )
        game.update { s ->
            val you = s.players.first { it.human }
            s.copy(players = s.players + you.copy(id = "p9", name = "Mara", role = Role.VENDOR, deviceId = "d-p9"))
        }
        guest(awayNights = nights)
        val card = assertNotNull(world.ui.awayCard)
        assertEquals("While you were away", card.title)
        assertEquals("You missed 3 days (${GameDate(7).dayLabel} to ${GameDate(9).dayLabel}).", card.missed)
        assertEquals(listOf(7, 8, 9).map { GameDate(it).dayLabel }, card.nights.map { it.title })
        assertEquals(listOf("Watered 6 plots", "Fed 2 animals", "2 eggs laid"), card.nights[0].lines)
        assertEquals(listOf("Watered 6 plots", "Harvested 12 kg tomato"), card.nights[1].lines)
        assertEquals("Wages ₱220", card.nights[0].wages)
        assertEquals(listOf("Stopped: not enough cash for their wages"), card.nights[2].lines)
        assertNull(card.nights[2].wages)
        assertEquals("Helpers' wages: ₱440", card.wages)
        assertEquals(
            "Helpers stopped on ${GameDate(9).dayLabel}: not enough cash for their wages.",
            card.stopped,
        )
        assertEquals(listOf("Mara bought 20 kg tomato from your board order."), card.between)
        assertTrue(card.news.isNotEmpty())
        assertNull(card.onHold)

        // It holds the world until Continue; the pause menu waits too.
        assertTrue(world.ui.holdsWalking)
        world.onAction(WorldAction.OpenPause)
        assertNull(world.ui.pause)
        world.onAction(WorldAction.CloseAwayCard)
        assertEquals(1, game.awaySeen)
        assertNull(world.ui.awayCard)
    }

    @Test
    fun nineNightsAwayPutTheOnHoldSectionFirst() = runTest {
        val world = world()
        game.update { it.copy(date = GameDate(20)) }
        // The host keeps the last 8 (maxAwayDays + 1): away days 2..9, the last two on hold.
        val nights = (2..9).map { day ->
            if (day > 7) {
                night(day, HelperNight(day, onHold = true, stopped = HelpersStopped.AWAY_TOO_LONG.takeIf { day == 8 }))
            } else {
                night(day, HelperNight(day, watered = 4, wages = 120))
            }
        }
        guest(awayNights = nights)
        val card = assertNotNull(world.ui.awayCard)
        assertEquals("You missed 9 days (${GameDate(11).dayLabel} to ${GameDate(19).dayLabel}).", card.missed)
        assertEquals(
            (12..17).map {
                GameDate(it).dayLabel
            },
            card.nights.map { it.title },
            "on-hold nights aren't listed",
        )
        assertEquals("Helpers' wages: ₱720", card.wages)
        assertEquals(
            "Helpers stopped after 7 days. Your crops stopped growing and the village fed your animals for free. " +
                "Everything starts again today.",
            card.onHold,
        )
        assertNull(card.stopped, "stopped for the 7 days, not for money")
        assertTrue(card.between.isEmpty())
    }

    @Test
    fun theAwayPlayerSeesNoAwayCardForOthers() = runTest {
        val world = world()
        guest()
        assertNull(world.ui.awayCard)
        assertTrue(running.server!!.players.none { it.today is PlayerToday.Away })
    }
}
