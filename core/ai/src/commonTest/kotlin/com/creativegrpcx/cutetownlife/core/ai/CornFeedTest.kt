package com.creativegrpcx.cutetownlife.core.ai

import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Animal
import com.creativegrpcx.cutetownlife.core.sim.AnimalKind
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.SOLO_PLAYER_ID
import com.creativegrpcx.cutetownlife.core.sim.Wholesale
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** CTL-404 (Design Review E4): the butcher brain feeds corn when the wholesale market sells it for less than feed. */
class CornFeedTest {
    private val t = Balance.DEFAULT.copy(stormTenthsPerSeason = emptyMap())

    /** A butcher with a full coop of grown hens, no feed, and the wholesale market holding [cornStock] corn. */
    private fun butcher(cornStock: Long): GameState = GameState.newButcher(seed = 1, t).let { state ->
        val hens = List(t.livestock.coopCapacity) { Animal(id = it + 1, kind = AnimalKind.CHICKEN, fedDays = 30) }
        state.copy(
            players = state.players.map { it.copy(animals = hens, feedGrams = 0) },
            wholesaleStock = state.wholesaleStock + (ItemIds.CORN to cornStock),
        )
    }

    private fun day1(cornStock: Long): ButcherBrain = ButcherBrain(Table(butcher(cornStock)), SOLO_PLAYER_ID).also {
        it.play(1)
        assertEquals(emptyList(), it.rejections)
    }

    @Test
    fun aCornGlutIsBoughtAsFeedAndNoFeedIsBought() {
        val normal = Wholesale.normalStock(t, t.basePopulation, ItemIds.CORN)
        // Ten times the normal stock: corn sells at its floor (half the middle price), about P17 a kg against the
        // butcher's P21.25 feed.
        val glut = day1(cornStock = normal * 10)
        assertTrue(glut.log.any { it.action is Action.BuyWholesale && it.action.itemId == ItemIds.CORN }, "buys corn")
        assertFalse(glut.log.any { it.action is Action.BuyFeed }, "no feed bought")
        assertTrue(glut.log.any { it.action == Action.FeedAnimals }, "fed on corn")

        // At the normal stock corn costs about P34 a kg: the brain buys feed instead.
        val usual = day1(cornStock = normal)
        assertFalse(usual.log.any { it.action is Action.BuyWholesale }, "no corn at the usual price")
        assertTrue(usual.log.any { it.action is Action.BuyFeed })
        assertTrue(usual.log.any { it.action == Action.FeedAnimals })
    }
}
