package com.creativegrpcx.cutetownlife.core.ai

import com.creativegrpcx.cutetownlife.core.model.ItemCategory
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.FishingSpot
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.PlayerAction
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.SOLO_PLAYER_ID
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.Tunables
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** CTL-702: the fisher brain (Design Review F1). */
class FisherBrainTest {
    private val t = Balance.DEFAULT.copy(stormTenthsPerSeason = emptyMap())

    /** A new fisher at Fishing [level] (its tutorial XP replaced), with [cash], on [tunables]. */
    private fun fisher(level: Int = 1, cash: Long? = null, tunables: Tunables = t, seed: Int = 1): FisherBrain {
        val start = GameState.newFisher(seed, tunables)
        val player: Player = start.players.single().let {
            it.copy(
                skillMilliXp = it.skillMilliXp + (Skill.FISHING to Balance.XP_FOR_LEVEL[level - 1] * 1_000),
                cash = cash ?: it.cash,
            )
        }
        return FisherBrain(Table(start.copy(players = listOf(player))), SOLO_PLAYER_ID)
    }

    private fun Brain.actions(day: Int? = null): List<Action> =
        log.filter { day == null || it.date.day == day }.map { it.action }

    private fun Brain.casts(day: Int? = null): List<Action.Cast> = actions(day).filterIsInstance<Action.Cast>()

    @Test
    fun itCastsAtThePondBeforeFishing2AndOnTheRiverFrom2() {
        val novice = fisher(level = 1).apply { play(1) }
        assertEquals(FishingSpot.POND, novice.casts().first().spot, "${novice.actions()}")
        val river = fisher(level = 2).apply { play(1) }
        assertTrue(river.casts().all { it.spot == FishingSpot.RIVER }, "${river.actions()}")
    }

    @Test
    fun itFishesEveryDayWithoutPassingOutOrARefusal() {
        val brain = fisher(level = 2)
        brain.play(60)
        assertEquals(emptyList(), brain.rejections)
        (1..60).forEach { day -> assertTrue(brain.casts(day).size >= 8, "day $day: ${brain.actions(day)}") }
        // Each morning's catch is sold before the wholesale market closes, with stamina left for it.
        assertTrue(brain.log.none { it.action is Action.ChooseWake }, "it never passed out")
    }

    @Test
    fun trapsFromFishing5AreSetAndCollectedTheNextMorning() {
        // CTL-802: at the default catch size (110%) a trap no longer pays back its ₱400 inside the purchase rule, so
        // this test runs on the catch size it was written for (400%).
        val big = t.copy(fishing = t.fishing.copy(fishKgPercent = 400))
        val early = fisher(level = 4, cash = 20_000, tunables = big).apply { play(3) }
        assertTrue(Action.BuyTrap !in early.actions(), "${early.actions()}")
        val brain = fisher(level = 5, cash = 20_000, tunables = big)
        brain.play(8)
        assertEquals(Action.BuyTrap, brain.actions(1).single { it == Action.BuyTrap })
        assertEquals(4, brain.state.players.single().fishing.traps, "one a day while they pay back")
        assertTrue(Action.SetTrap in brain.actions(2), "${brain.actions(2)}")
        assertTrue(brain.actions().any { it == Action.CollectTraps }, "${brain.actions()}")
        assertEquals(emptyList(), brain.rejections)
    }

    @Test
    fun baitOnlyWhenItPays() {
        val baited = fisher(level = 2).apply { play(3) }
        assertTrue(baited.actions().any { it is Action.BuyBait }, "${baited.actions()}")
        assertTrue(baited.casts(3).all { it.bait }, "${baited.actions(3)}")
        val dear = t.copy(fishing = t.fishing.copy(baitPrice = 500))
        val plain = fisher(level = 2, tunables = dear).apply { play(3) }
        assertTrue(plain.actions().none { it is Action.BuyBait }, "${plain.actions()}")
        assertTrue(plain.casts().none { it.bait })
    }

    @Test
    fun aStallOnlyWhenItsFishPayTheRent() {
        val stall = fisher(level = 2).apply { play(3) }
        assertTrue(Action.TakeStall in stall.actions(), "${stall.actions()}")
        assertTrue(stall.actions().any { it is Action.StockStall }, "${stall.actions()}")
        val rent = t.copy(stallRent = 100_000)
        val market = fisher(level = 2, tunables = rent).apply { play(3) }
        assertTrue(Action.TakeStall !in market.actions(), "${market.actions()}")
        assertTrue(market.actions().any { it is Action.SellWholesale }, "${market.actions()}")
        assertEquals(emptyList(), market.rejections)
    }

    @Test
    fun itPostsNoFishAVendorCantFill() {
        // CTL-882: a vendor that sold every fish yesterday would take them off the board, but vendors fill orders at
        // their 05:00 plan, and today's catch (2 days' shelf) spoils on tomorrow's night: no vendor can fill it
        // (CTL-853), so the fisher posts none and sells it wholesale instead. No stall: its rent is out of reach.
        val start = GameState.newFisher(seed = 1, t.copy(stallRent = 100_000))
        val fish = Catalog.all.filter { it.category == ItemCategory.FISH }.associate { it.id to 100L }
        val vendor = GameState.newVendor(seed = 1, t).players.single().copy(id = "p2", soldYesterday = fish)
        val player = start.players.single().let {
            it.copy(skillMilliXp = it.skillMilliXp + (Skill.FISHING to Balance.XP_FOR_LEVEL[1] * 1_000))
        }
        val table = Table(start.copy(players = listOf(player, vendor)))
        val brain = FisherBrain(table, SOLO_PLAYER_ID)
        repeat(3) {
            // The vendor goes to bed at once, so the night comes when the fisher sleeps.
            table.apply(PlayerAction("p2", Action.Sleep))
            brain.playDay()
            brain.wake()
        }
        assertTrue(brain.casts().isNotEmpty())
        assertTrue(brain.actions().none { it is Action.PostOrder }, "${brain.actions()}")
        assertTrue(brain.actions().any { it is Action.SellWholesale }, "${brain.actions()}")
        assertEquals(emptyList(), brain.rejections)
    }

    @Test
    fun theFisherSeatGetsTheFisherBrain() {
        val table = Table(GameState.newFisher(seed = 1))
        assertIs<FisherBrain>(brainFor(Role.FISHER, table, SOLO_PLAYER_ID))
    }
}
