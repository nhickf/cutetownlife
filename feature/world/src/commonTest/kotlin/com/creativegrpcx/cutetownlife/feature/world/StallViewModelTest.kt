package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.HaggleAnswer
import com.creativegrpcx.cutetownlife.core.sim.Haggling
import com.creativegrpcx.cutetownlife.core.sim.Inventory
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.Stall
import com.creativegrpcx.cutetownlife.core.sim.Tier
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.level
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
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

/** Your stall through the world screen, on the real engine (CTL-604): stock it, tend it, answer a haggler. */
@OptIn(ExperimentalCoroutinesApi::class)
class StallViewModelTest {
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

    /** The human leases a stall and holds [tomatoes] tomatoes. */
    private fun leaseAStall(tomatoes: Long = 40) = game.update { s ->
        s.copy(
            players = s.players.map {
                if (it.human) it.copy(stall = Stall(), inventory = Inventory.of(ItemIds.TOMATO to tomatoes)) else it
            },
        )
    }

    /** Beside the stall (it lies at (7..8, 4)), the sheet open. */
    private fun WorldViewModel.openStall() {
        onAction(WorldAction.Moved(STALL_SIDE))
        assertEquals(Verb.Stall, ui.inReach?.verb)
        onAction(WorldAction.Use)
    }

    @Test
    fun withoutALeaseTheStallSaysSo() = runTest {
        val world = world()
        world.onAction(WorldAction.Moved(STALL_SIDE))
        val reach = assertNotNull(world.ui.inReach)
        assertEquals(Verb.Stall, reach.verb)
        assertEquals("No stall", reach.blocked?.label)
        world.onAction(WorldAction.Use)
        assertNull(world.ui.stall)
        assertEquals(ToastType.Warning, world.ui.toast?.type)
    }

    @Test
    fun stockTheStallThenTendItAndCounterAHaggler() = runTest {
        leaseAStall()
        val world = world()
        world.openStall()
        val sheet = assertNotNull(world.ui.stall)
        assertEquals("Shoppers come from 06:00. Stock up before then.", sheet.wave)
        assertEquals(ItemIds.TOMATO, sheet.selected)
        assertEquals(Tier.FAIR, sheet.tier)
        assertTrue(sheet.maxQuantity in 1..35, "the display's cap: ${sheet.maxQuantity}")
        assertEquals(sheet.maxQuantity, sheet.quantity, "all the room allows by default")
        assertTrue(sheet.prices.getValue(Tier.FAIR).startsWith("≈ ₱"))
        assertTrue(!sheet.canTend, "nothing to tend yet")

        world.onAction(WorldAction.ChooseTier(Tier.PREMIUM))
        world.onAction(WorldAction.ChooseTier(Tier.FAIR))
        world.onAction(WorldAction.StockStall)
        assertEquals(ToastType.Positive, world.ui.toast?.type, world.ui.toast?.message)
        val stocked = assertNotNull(world.ui.stall)
        assertEquals(1, stocked.onDisplay.size)
        assertEquals("0 of ${sheet.maxQuantity} sold so far", stocked.onDisplay.single().line)
        assertTrue(stocked.canTend)

        // Tend half an hour at a time until a haggler comes.
        while (world.ui.haggle == null && player.clock < Clock.at(19, 0)) world.onAction(WorldAction.TendStall)
        val haggle = assertNotNull(world.ui.haggle, "a haggler by evening")
        val waiting = assertNotNull(player.haggle)
        assertEquals("tomato", haggle.item)
        val tunables = game.game.value!!.state.tunables
        assertEquals(Haggling.counterChancePercent(tunables, player.level(Skill.BUSINESS)), haggle.counterChance)
        assertTrue(world.ui.stall!!.onDisplay.single().line.first() != '0', "sales show as the waves pass")
        assertTrue(!world.ui.stall!!.canTend, "answer first")

        world.onAction(WorldAction.AnswerHaggle(HaggleAnswer.COUNTER))
        assertNull(world.ui.haggle)
        val deal = player.haggleDeals.single()
        assertEquals(waiting, deal.haggle)
        assertEquals(HaggleAnswer.COUNTER, deal.answer)
        val toast = assertNotNull(world.ui.toast).message
        if (deal.pricePercent != null) {
            assertEquals(Haggling.counterPercent(waiting.offerPercent), deal.pricePercent)
            assertEquals("They took it at ${haggle.counter}.", toast)
        } else {
            assertEquals("They walked away.", toast)
        }
        assertEquals(1, player.hagglePromptsToday)
    }

    private companion object {
        /** Above the stall's right half. */
        val STALL_SIDE = Tile(8, 3)
    }
}
