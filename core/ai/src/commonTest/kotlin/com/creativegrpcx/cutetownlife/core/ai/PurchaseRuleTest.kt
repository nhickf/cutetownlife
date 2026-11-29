package com.creativegrpcx.cutetownlife.core.ai

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.Difficulty
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.SOLO_PLAYER_ID
import com.creativegrpcx.cutetownlife.core.sim.Upgrade
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** CTL-312: the shared purchase rule, by difficulty, on a fixed state. */
class PurchaseRuleTest {
    /**
     * No storms, and no land tax in the reserve (CTL-407), so the reserve is the week of costs alone. The vendor lists
     * nothing, so it keeps its empty stall (CTL-412) only with stallIdleDays out of reach. The paybacks below are
     * for a ₱3,000 display (its price before CTL-501).
     */
    private val t = Balance.DEFAULT.copy(
        stormTenthsPerSeason = emptyMap(),
        landTaxPermille = 0,
        stallIdleDays = 1_000,
        stallDisplayPrice = 3_000,
    )
    private val display = Purchase.Store(Upgrade.STALL_DISPLAY)

    /** A vendor that does nothing all day but note the display as worth [gain] pesos a day. */
    private class FixedGain(table: GameTable, difficulty: Difficulty?, private val gain: Double) :
        Brain(table, SOLO_PLAYER_ID, difficulty = difficulty) {
        override val name = "Fixed"

        override fun planDay() = noteGain(Purchase.Store(Upgrade.STALL_DISPLAY), gain)

        override fun purchaseOptions(): List<Purchase> =
            if (player.stallDisplay) emptyList() else listOf(Purchase.Store(Upgrade.STALL_DISPLAY))
    }

    /** The day (1-based) the display is bought within [days], or null: a vendor with [cash], from [startDay]. */
    private fun boughtOn(
        difficulty: Difficulty?,
        gain: Double,
        cash: Long = 10_000,
        startDay: Int = 1,
        days: Int = 12,
    ): Int? {
        val start = GameState.newVendor(seed = 1, t).let { state ->
            state.copy(date = GameDate(startDay), players = state.players.map { it.copy(cash = cash) })
        }
        val brain = FixedGain(Table(start), difficulty, gain)
        brain.play(days)
        return brain.log.firstOrNull { it.action == Action.BuyUpgrade(Upgrade.STALL_DISPLAY) }?.date?.day
    }

    @Test
    fun theLimitsAreFifteenTenAndTheRestOfTheSeason() {
        assertEquals(15, PurchaseRule.paybackLimitDays(t, Difficulty.EASY, GameDate(1)))
        assertEquals(10, PurchaseRule.paybackLimitDays(t, Difficulty.NORMAL, GameDate(1)))
        assertEquals(10, PurchaseRule.paybackLimitDays(t, null, GameDate(1))) // a human bot buys like Normal
        assertEquals(28, PurchaseRule.paybackLimitDays(t, Difficulty.HARD, GameDate(1)))
        assertEquals(1, PurchaseRule.paybackLimitDays(t, Difficulty.HARD, GameDate(28)))
        assertTrue(PurchaseRule.shouldBuy(3_000, 300.0, cash = 4_000, reserve = 1_000, limitDays = 10))
        assertFalse(PurchaseRule.shouldBuy(3_000, 300.0, cash = 3_999, reserve = 1_000, limitDays = 10))
        assertFalse(PurchaseRule.shouldBuy(3_000, 299.0, cash = 10_000, reserve = 0, limitDays = 10))
        assertFalse(PurchaseRule.shouldBuy(3_000, 0.0, cash = 10_000, reserve = 0, limitDays = 10))
    }

    @Test
    fun hardBuysTheFirstDayItPaysBackWithinTheSeasonNormalWaitsForTenEasyForFifteen() {
        // The gain is first remembered on day 2 (day 1's estimate, with that night's costs).
        // Payback 20 days (P150 a day): within the season for Hard only.
        assertEquals(2, boughtOn(Difficulty.HARD, 150.0))
        assertNull(boughtOn(Difficulty.EASY, 150.0))
        assertNull(boughtOn(Difficulty.NORMAL, 150.0))
        // Payback 12 days (P250): Easy and Hard, not Normal.
        assertEquals(2, boughtOn(Difficulty.EASY, 250.0))
        assertNull(boughtOn(Difficulty.NORMAL, 250.0))
        // Payback 7.5 days (P400): every difficulty, and a human bot.
        listOf(Difficulty.EASY, Difficulty.NORMAL, Difficulty.HARD, null).forEach {
            assertEquals(2, boughtOn(it, 400.0), "$it")
        }
        // Late in the season Hard's limit is the days left: payback 20 on day 15 (14 days left) doesn't buy.
        assertNull(boughtOn(Difficulty.HARD, 150.0, startDay = 15, days = 10))
    }

    @Test
    fun noneBuysWhenLessThanAWeekOfCostsWouldStayInCash() {
        // The vendor's running costs are its stall rent, P100 a night: a week is P700.
        val week = 7 * t.stallRent
        val price = t.stallDisplayPrice
        // Cash at the start; the first night's rent (P100) is paid before day 2's purchase.
        Difficulty.entries.forEach { difficulty ->
            assertNull(boughtOn(difficulty, 1_000.0, cash = price + week - 1 + t.stallRent), "$difficulty")
            assertEquals(2, boughtOn(difficulty, 1_000.0, cash = price + week + t.stallRent), "$difficulty")
        }
    }

    @Test
    fun theSameSeedAndDifficultyGiveTheSameActions() {
        fun actions(seed: Int, styleSeed: Int, difficulty: Difficulty) = VendorBrain(
            Table(GameState.newVendor(seed)),
            SOLO_PLAYER_ID,
            styleSeed = styleSeed,
            difficulty = difficulty,
        )
            .apply { play(30) }.log.map { it.date to it.action }
        Difficulty.entries.forEach { difficulty ->
            assertEquals(actions(1, 7, difficulty), actions(1, 7, difficulty), "$difficulty")
        }
        // An Easy vendor's tier mistakes come from its own stream: another style seed lists differently.
        assertTrue(actions(1, 7, Difficulty.EASY) != actions(1, 8, Difficulty.EASY))
    }
}
