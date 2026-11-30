package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.TOMATO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HaggleTest {
    private val GameState.player: Player get() = players.single()

    /** A big display, so a day sells enough units for many haggles. */
    private val wide = Balance.DEFAULT.copy(displayAllowance = 10_000, stallCap = 10_000)

    /** [wide] with haggling's numbers changed. */
    private fun wide(change: HaggleTunables.() -> HaggleTunables) = wide.copy(haggling = wide.haggling.change())

    private val noHaggles = wide { copy(chancePercent = 0) }

    /** A vendor-less player with a stall and [tomatoes] stocked at [tier] from 05:45, in world [seed]. */
    private fun stocked(
        tomatoes: Long = 300,
        tier: Tier = Tier.FAIR,
        seed: Int = 1,
        tunables: Tunables = wide,
        regulars: Int = 10,
    ): GameState {
        val state = GameState.new(seed, tunables)
        val player = state.player.copy(
            clock = Clock.at(5, 45),
            stall = Stall(),
            regulars = regulars,
            inventory = Inventory.of(TOMATO to tomatoes),
        )
        return state.copy(players = listOf(player)).act(Action.StockStall(TOMATO, tomatoes, tier))
    }

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, action)
        assertEquals(null, outcome.rejection, "$action")
        return outcome.state
    }

    /** Tends the stall half an hour at a time until the buyers go home, answering every prompt with [answer]. */
    private fun GameState.tendAllDay(answer: (Haggle) -> HaggleAnswer): GameState {
        var state = this
        while (state.player.clock < Clock.at(19, 0)) {
            state = state.act(Action.TendStall(30))
            state.player.haggle?.let { state = state.act(Action.AnswerHaggle(answer(it))) }
        }
        return state
    }

    private fun night(state: GameState): StallSale = StallSales.resolve(state).sales.single()

    @Test
    fun theTierBandsRunHalfwayToTheNeighbouringTiers() {
        val t = Balance.DEFAULT
        assertEquals(82.0..94.0, Haggling.band(t, Tier.CHEAP))
        assertEquals(94.0..107.5, Haggling.band(t, Tier.FAIR))
        assertEquals(107.5..122.5, Haggling.band(t, Tier.PREMIUM))
        // 95% of Fair is 95, inside; 93% is 93, below it. 94% of Premium (115) is 108.1, inside.
        assertTrue(Haggling.inBand(t, Tier.FAIR, 95))
        assertTrue(!Haggling.inBand(t, Tier.FAIR, 93))
        assertTrue(Haggling.inBand(t, Tier.PREMIUM, 94))
        assertEquals(93, Haggling.counterPercent(85))
        assertEquals(55, Haggling.counterChancePercent(t, 1))
        assertEquals(90, Haggling.counterChancePercent(t, 10))
    }

    @Test
    fun aboutOneUnitInTenGoesToAHaggler() {
        val sale = night(stocked(tomatoes = 300))
        // Tomato demand is 100 a day in the base village; the player sells most of it.
        assertTrue(sale.sold > 60, "${sale.sold}")
        assertTrue(sale.haggles in 1..sale.sold.toInt() / 4, "${sale.haggles} of ${sale.sold}")
        val none = night(stocked(tomatoes = 300, tunables = noHaggles))
        assertEquals(0, none.haggles)
        assertEquals(none.sold, sale.sold)
    }

    @Test
    fun thePromptCapHoldsAndTheRestSettleAlone() {
        val day = stocked().tendAllDay { HaggleAnswer.ACCEPT }
        assertEquals(3, day.player.hagglePromptsToday)
        assertEquals(3, day.player.haggleDeals.size)
        assertNull(day.player.haggle)
        // More hagglers came than prompts: the others settled at night.
        assertTrue(night(day).haggles > 3, "${night(day).haggles}")
        // With the prompts used up, tending only lets the time pass.
        val more = day.copy(players = listOf(day.player.copy(clock = Clock.at(12, 0)))).act(Action.TendStall(60))
        assertNull(more.player.haggle)
        assertEquals(Clock.at(13, 0), more.player.clock)
    }

    @Test
    fun tendingStopsAtTheFirstHaggler() {
        val tended = stocked().act(Action.TendStall(600))
        val haggle = assertNotNull(tended.player.haggle)
        assertTrue(tended.player.clock < Clock.at(15, 45), "${tended.player.clock}")
        assertEquals(TOMATO, haggle.itemId)
        assertTrue(haggle.offerPercent in 85..95)
        // One haggler at a time: answer first.
        assertEquals(Rejection.HagglePending, reduce(tended, Action.TendStall(30)).rejection)
        assertEquals(Rejection.NoHagglePending, reduce(stocked(), Action.AnswerHaggle(HaggleAnswer.ACCEPT)).rejection)
    }

    @Test
    fun autoSettledHagglesStayInsideTheTierBand() {
        // Every unit haggles, at one fixed offer: what each unit pays, over the tier price without haggles, is the
        // offer when it is inside the band and the tier price when not, so the price stays inside the band.
        for (tier in Tier.entries) {
            val plain = night(stocked(tier = tier, tunables = noHaggles))
            for (offer in 85..95) {
                val t = wide { copy(chancePercent = 100, offerMinPercent = offer, offerMaxPercent = offer) }
                val sale = night(stocked(tier = tier, tunables = t))
                assertEquals(sale.sold.toInt(), sale.haggles)
                val paid = sale.income.toDouble() / plain.income * 100 // percent of the tier price
                val ofReference = paid * tier.priceFactor(t)
                val band = Haggling.band(t, tier)
                assertTrue(ofReference in band.start - 0.2..band.endInclusive + 0.2, "$tier $offer: $ofReference")
                val expected = if (Haggling.inBand(t, tier, offer)) offer.toDouble() else 100.0
                assertEquals(expected, paid, 0.2, "$tier $offer")
            }
        }
    }

    @Test
    fun theSameSeedHagglesTheSameWay() {
        val one = stocked(seed = 7).tendAllDay { HaggleAnswer.COUNTER }
        val two = stocked(seed = 7).tendAllDay { HaggleAnswer.COUNTER }
        assertEquals(one.player.haggleDeals, two.player.haggleDeals)
        assertEquals(StallSales.resolve(one), StallSales.resolve(two))
        val other = stocked(seed = 8).tendAllDay { HaggleAnswer.COUNTER }
        assertNotEquals(one.player.haggleDeals, other.player.haggleDeals)
    }

    @Test
    fun acceptingSellsAtTheOfferAndWinsARegular() {
        val tended = stocked().act(Action.TendStall(600))
        val haggle = assertNotNull(tended.player.haggle)
        val accepted = tended.act(Action.AnswerHaggle(HaggleAnswer.ACCEPT))
        assertEquals(HaggleDeal(haggle, HaggleAnswer.ACCEPT, haggle.offerPercent), accepted.player.haggleDeals.single())
        val baseline = StallSales.resolve(tended).state.player.regulars // the haggler settled alone
        assertEquals(baseline + 1, StallSales.resolve(accepted).state.player.regulars)
    }

    @Test
    fun aDeclinedShopperLeavesAndTooManyDeclinesCostARegular() {
        val tended = stocked().act(Action.TendStall(600))
        val declined = tended.act(Action.AnswerHaggle(HaggleAnswer.DECLINE))
        assertEquals(night(tended).sold - 1, night(declined).sold)
        // Two declines a day are free; the third costs a regular.
        val day = stocked().tendAllDay { HaggleAnswer.DECLINE }
        val accepting = stocked().tendAllDay { HaggleAnswer.ACCEPT }
        val regulars = { s: GameState -> StallSales.resolve(s).state.player.regulars }
        assertEquals(regulars(accepting) - 3 - 1, regulars(day))
    }

    @Test
    fun aCounterSellsAtTheMidpointOrTheShopperLeaves() {
        val outcomes = (1..40).map { seed ->
            val tended = stocked(seed = seed).act(Action.TendStall(600))
            val haggle = assertNotNull(tended.player.haggle)
            val deal = tended.act(Action.AnswerHaggle(HaggleAnswer.COUNTER)).player.haggleDeals.single()
            assertTrue(deal.pricePercent == null || deal.pricePercent == Haggling.counterPercent(haggle.offerPercent))
            deal.pricePercent != null
        }
        // Business 1 counters succeed 55% of the time.
        val won = outcomes.count { it }
        assertTrue(won in 12..32, "$won of 40")
    }

    @Test
    fun eachHagglePaysHaggleXp() {
        val withHaggles = StallSales.resolve(stocked()).let { it.sales.single().haggles to it.state.player }
        val without = StallSales.resolve(stocked(tunables = noHaggles)).state.player
        val (haggles, player) = withHaggles
        // Business is not this role-less player's core skill: 5 XP a haggle as it is.
        assertEquals(without.xp(Skill.BUSINESS) + 5L * haggles, player.xp(Skill.BUSINESS))
    }

    @Test
    fun theNightClearsTheDaysHaggles() {
        val tended = stocked().act(Action.TendStall(600))
        val morning = tended.act(Action.Sleep)
        assertNull(morning.player.haggle)
        assertEquals(0, morning.player.hagglePromptsToday)
        assertTrue(morning.player.haggleDeals.isEmpty())
    }
}
