package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.TOMATO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** Giving up the stall and taking it again (CTL-412). */
class GiveUpStallTest {
    private val GameState.player: Player get() = players.single()

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, action)
        assertEquals(null, outcome.rejection, "$action")
        return outcome.state
    }

    /** A vendor at 05:45 holding 20 tomatoes, with its stall lease. */
    private fun vendor(): GameState = GameState.newVendor(seed = 1).let { state ->
        state.copy(
            players = listOf(state.player.copy(clock = Clock.at(5, 45), inventory = Inventory.of(TOMATO to 20L))),
        )
    }

    @Test
    fun afterGivingUpTheStallNoRentIsChargedAndListedGoodsComeBack() {
        val stocked = vendor().act(Action.StockStall(TOMATO, 20, Tier.FAIR))
        assertEquals(0, stocked.player.inventory.count(TOMATO))

        val givenUp = stocked.act(Action.GiveUpStall)
        assertNull(givenUp.player.stall)
        assertEquals(20, givenUp.player.inventory.count(TOMATO))
        assertEquals(stocked.player.clock + Balance.DEFAULT.errandCost.minutes, givenUp.player.clock)

        val night = givenUp.act(Action.Sleep)
        val mine = night.lastNight!!.players.single()
        assertEquals(0, mine.rent)
        assertEquals(emptyList(), mine.sales)
        assertEquals(givenUp.player.cash, night.player.cash)
        assertEquals(0, night.player.debt)
    }

    @Test
    fun aStallGivenUpCanBeTakenAgainAndPaysRentFromThatNight() {
        val givenUp = vendor().act(Action.GiveUpStall).act(Action.Sleep)
        assertEquals(Rejection.NoStall, reduce(givenUp, Action.StockStall(TOMATO, 5, Tier.FAIR)).rejection)
        assertEquals(Rejection.NoStall, reduce(givenUp, Action.GiveUpStall).rejection)

        val taken = givenUp.act(Action.TakeStall)
        assertNotNull(taken.player.stall)
        assertEquals(givenUp.player.cash, taken.player.cash) // no price up front: the lease costs its nightly rent
        assertEquals(Rejection.HasStall, reduce(taken, Action.TakeStall).rejection)

        val night = taken.act(Action.StockStall(TOMATO, 5, Tier.FAIR)).act(Action.Sleep)
        val mine = night.lastNight!!.players.single()
        assertEquals(Balance.DEFAULT.stallRent, mine.rent)
        assertEquals(5, mine.sales.single().stocked)
    }

    @Test
    fun givingUpKeepsTheDaysDisplayRoomSpent() {
        val stocked = vendor().act(Action.StockStall(TOMATO, 20, Tier.FAIR))
        val again = stocked.act(Action.GiveUpStall).act(Action.TakeStall)
        assertEquals(stocked.displayRoom(SOLO_PLAYER_ID, TOMATO), again.displayRoom(SOLO_PLAYER_ID, TOMATO))
    }
}
