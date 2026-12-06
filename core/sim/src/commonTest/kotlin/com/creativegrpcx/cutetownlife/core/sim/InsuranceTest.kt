package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** CTL-843: crop insurance at the cooperative's bank window, and its payout on a landfall night. */
class InsuranceTest {
    private val GameState.player: Player get() = players.single()

    private fun GameState.withPlayer(change: (Player) -> Player) = copy(players = listOf(change(player)))

    private fun GameState.at(clock: Clock) = withPlayer { it.copy(clock = clock) }

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, action)
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun growing() = Plot.Growing(ItemIds.RICE, 2, wateredToday = false, daysNeeded = 6, yieldUnits = 40, 0)

    /** A farmer on Rainy day [dayOfSeason] at the bank window's opening, two rice plots and an empty one, no storms rolled. */
    private fun farm(dayOfSeason: Int = 1, cash: Long = 5_000): GameState = GameState.newFarmer(seed = 1)
        .let {
            it.copy(date = GameDate(28 + dayOfSeason), tunables = it.tunables.copy(stormTenthsPerSeason = emptyMap()))
        }
        .withPlayer { it.copy(cash = cash, plots = listOf(growing(), growing(), Plot.Empty)) }
        .at(Clock.at(8, 0))

    /** [state] with a [strength] storm taking [lossPercent] landing tomorrow morning. */
    private fun stormTomorrow(state: GameState, strength: StormStrength, lossPercent: Int) = state.copy(
        storms = listOf(Storm(strength, landsOn = state.date.next(), announcedOn = state.date, lossPercent)),
    )

    @Test
    fun thePremiumIs180ARainyPlotAndCoversTheSeason() {
        val bought = farm(dayOfSeason = 3).act(Action.BuyCropInsurance)

        assertEquals(540, Balance.DEFAULT.insurance.premiumPerPlot.getValue(Season.RAINY) * 3)
        assertEquals(5_000 - 540, bought.player.cash)
        assertEquals(-540, bought.player.flowsToday[MoneyFlow.INSURANCE_PREMIUM])
        assertEquals(FlowClass.SINK, MoneyFlow.INSURANCE_PREMIUM.flowClass)
        assertEquals(GameDate(29), bought.player.insuredSeason)
        assertTrue(bought.player.insuredOn(GameDate(56)))
        assertEquals(Clock.at(8, 10), bought.player.clock) // an errand
    }

    @Test
    fun inflationRaisesThePremium() {
        val state = farm().copy(priceIndexPermille = 1_100)
        assertEquals(198L * 3, state.insurancePremium(state.player))
    }

    @Test
    fun thePremiumFollowsTheSeasonsStormRisk() {
        // Priced by the season's storm risk (auto-PO on PR #239): ₱700 a plot in the Typhoon season.
        val typhoon = farm().copy(date = GameDate(57))
        assertEquals(2_100, typhoon.insurancePremium(typhoon.player))
        // The Dry and Cool seasons have no policy.
        for (day in listOf(1, 85)) {
            val calm = farm().copy(date = GameDate(day))
            assertEquals(0, calm.insurancePremium(calm.player))
            assertEquals(Rejection.NoStormRisk, reduce(calm, Action.BuyCropInsurance).rejection)
        }
    }

    @Test
    fun refusedOnDay4TwiceWithoutCashOrWhenClosed() {
        assertEquals(Rejection.TooLateToInsure(3), reduce(farm(dayOfSeason = 4), Action.BuyCropInsurance).rejection)

        val bought = farm().act(Action.BuyCropInsurance)
        assertEquals(Rejection.AlreadyInsured, reduce(bought, Action.BuyCropInsurance).rejection)

        assertEquals(
            Rejection.NotEnoughCash(needed = 540, available = 539),
            reduce(farm(cash = 539), Action.BuyCropInsurance).rejection,
        )
        // No debt: a player in debt with no cash is refused too.
        val broke = farm(cash = 0).withPlayer { it.copy(debt = 500) }
        assertEquals(Rejection.NotEnoughCash(540, 0), reduce(broke, Action.BuyCropInsurance).rejection)

        assertEquals(Rejection.CooperativeClosed, reduce(farm().at(Clock.at(7, 0)), Action.BuyCropInsurance).rejection)
        val noField = farm().withPlayer { it.copy(plots = emptyList()) }
        assertEquals(Rejection.NothingToInsure, reduce(noField, Action.BuyCropInsurance).rejection)
    }

    @Test
    fun aLandfallNightPaysHalfTheFlattenedKgAtTheMiddle() {
        val insured = farm().act(Action.BuyCropInsurance)
        val landed = stormTomorrow(insured, StormStrength.TYPHOON, 50).act(Action.Sleep)
        // Two plots of 40 kg lose 20 kg each: the claim waits for tonight.
        assertEquals(mapOf(ItemIds.RICE to 40L), landed.player.insuranceClaim)
        assertEquals(0, landed.lastNight!!.players.single().insurancePayout)

        val middle = landed.wholesaleMiddle(ItemIds.RICE)
        val expected = (40 * middle * 50 + 50) / 100
        assertEquals(expected, landed.insurancePayout(landed.player))
        val night = landed.at(Clock.at(20, 0)).act(Action.Sleep)

        val summary = night.lastNight!!.players.single()
        assertEquals(expected, summary.insurancePayout)
        assertEquals(expected, summary.flows[MoneyFlow.INSURANCE_PAYOUT])
        assertEquals(FlowClass.FAUCET, MoneyFlow.INSURANCE_PAYOUT.flowClass)
        assertTrue(night.player.insuranceClaim.isEmpty())
        // Paid once: the next night pays nothing.
        assertEquals(0, night.act(Action.Sleep).lastNight!!.players.single().insurancePayout)
    }

    @Test
    fun aSuperTyphoonThatClearsTheFieldClaimsEveryKg() {
        val insured = farm().act(Action.BuyCropInsurance)
        val landed = stormTomorrow(insured, StormStrength.SUPER_TYPHOON, 100).act(Action.Sleep)
        assertEquals(mapOf(ItemIds.RICE to 80L), landed.player.insuranceClaim)
    }

    @Test
    fun noPayoutUninsuredOrWithNoCrops() {
        val uninsured = stormTomorrow(farm(), StormStrength.TYPHOON, 50).act(Action.Sleep)
        assertTrue(uninsured.player.insuranceClaim.isEmpty())
        assertEquals(0, uninsured.act(Action.Sleep).lastNight!!.players.single().insurancePayout)

        val bare = farm().act(Action.BuyCropInsurance).withPlayer { it.copy(plots = List(3) { Plot.Empty }) }
        val landed = stormTomorrow(bare, StormStrength.SUPER_TYPHOON, 100).act(Action.Sleep)
        assertTrue(landed.player.insuranceClaim.isEmpty())
        assertEquals(0, landed.act(Action.Sleep).lastNight!!.players.single().insurancePayout)
    }

    @Test
    fun theNextSeasonIsNotCovered() {
        // Bought in the Rainy season; a storm on the Typhoon season's first morning finds no policy.
        val insured = farm().act(Action.BuyCropInsurance).copy(date = GameDate(56))
        val landed = stormTomorrow(insured, StormStrength.TYPHOON, 50).act(Action.Sleep)
        assertEquals(GameDate(57), landed.date)
        assertTrue(landed.player.insuranceClaim.isEmpty())
        // And it can be bought again for the new season.
        val again = landed.at(Clock.at(8, 0)).act(Action.BuyCropInsurance)
        assertEquals(GameDate(57), again.player.insuredSeason)
    }
}
