package com.creativegrpcx.cutetownlife.core.ai

import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Animal
import com.creativegrpcx.cutetownlife.core.sim.AnimalKind
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.SOLO_PLAYER_ID
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.feedPrice
import com.creativegrpcx.cutetownlife.core.sim.level
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** CTL-403 (Design Review E1): a brain keeps the feed for what it owns and what it buys before it buys an animal. */
class FeedReserveTest {
    /** No storms, and no land tax in the reserve (CTL-407), so the reserve is the feed and the week of costs alone. */
    private val t = Balance.DEFAULT.copy(stormTenthsPerSeason = emptyMap(), landTaxPermille = 0)
    private val l = t.livestock

    /**
     * A butcher at Livestock 2 with a full coop of grown hens and their feed for today and [Tunables.reserveCostDays]
     * more, so the only purchase left is a piglet, holding [cash].
     */
    private fun butcher(cash: Long): GameState = GameState.newButcher(seed = 1, t).let { state ->
        val hens = List(l.coopCapacity) { Animal(id = it + 1, kind = AnimalKind.CHICKEN, fedDays = 30) }
        state.copy(
            players = state.players.map {
                it.copy(
                    cash = cash,
                    animals = hens,
                    feedGrams = l.coopCapacity * l.chickenFeedGrams * (t.reserveCostDays + 1),
                    skillMilliXp = it.skillMilliXp + (Skill.LIVESTOCK to Balance.XP_FOR_LEVEL[1] * 1_000),
                )
            },
        )
    }

    /** Whether the brain buys a piglet on day 1 with [cash]. */
    private fun buysPiglet(cash: Long): Boolean {
        val brain = ButcherBrain(Table(butcher(cash)), SOLO_PLAYER_ID)
        brain.play(1)
        assertEquals(emptyList(), brain.rejections)
        return brain.log.any { it.action == Action.BuyAnimal(AnimalKind.PIG) }
    }

    @Test
    fun aButcherWithCashForOnePigletButNotItsFeedDoesNotBuyIt() {
        val start = butcher(0).players.single()
        assertEquals(l.pigletLivestockLevel, start.level(Skill.LIVESTOCK))
        // The hens' week is in stock; the piglet's 2 kg a day until it is ready (21 fed days, longer than the
        // week) is not, nor the hens' feed past their week.
        val henGramsAfterToday = l.coopCapacity * l.chickenFeedGrams * t.reserveCostDays
        val grams = (l.coopCapacity * l.chickenFeedGrams + l.pigFeedGrams) * l.pigReadyFedDays - henGramsAfterToday
        val feed = t.feedPrice(start, (grams + 999) / 1_000)

        assertFalse(buysPiglet(l.pigletPrice), "cash for exactly one piglet")
        assertFalse(buysPiglet(l.pigletPrice + feed - 1), "one peso short of its feed")
        assertTrue(buysPiglet(l.pigletPrice + feed), "the piglet and its feed")
    }
}
