package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.ItemCategory
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** CTL-901: rings and bands at Ramon's forge, the proposal and breaking up. */
class RingsTest {
    private val t = Balance.DEFAULT.relationships
    private val simple = ItemIds.SIMPLE_RING
    private val fine = ItemIds.FINE_RING
    private val bands = ItemIds.WEDDING_BANDS

    private fun GameState.p(id: String = "p1"): Player = players.first { it.id == id }

    private fun GameState.withPlayer(id: String = "p1", change: (Player) -> Player) =
        copy(players = players.map { if (it.id == id) change(it) else it })

    private fun GameState.act(action: Action, id: String = "p1"): Outcome {
        val outcome = reduce(this, PlayerAction(id, action))
        assertNull(outcome.rejection, "$action")
        return outcome
    }

    private fun GameState.refused(action: Action, id: String = "p1"): Rejection? =
        reduce(this, PlayerAction(id, action)).rejection

    private fun GameState.noStorms() = copy(tunables = tunables.copy(stormTenthsPerSeason = emptyMap()))

    /** A farmer on day 3 (a Wednesday, nobody's birthday) at [clock] with [cash]. */
    private fun farmer(clock: Clock = Clock.at(9, 0), cash: Long = 10_000) =
        GameState.newFarmer(seed = 1).noStorms().copy(date = GameDate(3)).withPlayer {
            it.copy(clock = clock, cash = cash)
        }

    private fun GameState.withPoints(villager: String, points: Int) = withPlayer {
        it.copy(friendship = it.friendship + (villager to Friendship(points = points, met = true)))
    }

    private fun GameState.withItem(itemId: String, n: Long = 1) =
        withPlayer { it.copy(inventory = it.inventory.add(itemId, n, date)) }

    private fun GameState.dating(villager: String) =
        withPlayer { it.copy(partner = Partner(villager, since = GameDate(1))) }

    private fun GameState.withMining(level: Int) = withPlayer {
        it.copy(skillMilliXp = it.skillMilliXp + (Skill.MINING to Balance.XP_FOR_LEVEL[level - 1] * 1_000))
    }

    @Test
    fun theDefaults() {
        assertEquals(10, t.proposeHearts)
        assertEquals(3_000L, t.simpleRingPesos)
        assertEquals(6_000L, t.fineRingPesos)
        assertEquals(5, t.ringMiningLevel)
        assertEquals(300L, t.ringMakePesos)
        assertEquals(30, t.ringMakeMinutes)
        assertEquals(200L, t.bandsMakePesos)
        assertEquals(2_500L, t.bandsOrderPesos)
        // The numbers are nested in relationships: Tunables' constructor keeps its slots.
        assertEquals(4, Tunables.CONSTRUCTOR_SLOTS_LEFT) // CTL-915, CTL-926, CTL-932 and CTL-941 took one each
    }

    @Test
    fun ringsAndBandsAreJewelryKeptForeverAndNeverTraded() {
        listOf(simple to 3_000, fine to 6_000, bands to 2_500).forEach { (id, price) ->
            val item = Catalog.item(id)
            assertEquals(ItemCategory.JEWELRY, item.category, id)
            assertEquals(price, item.basePrice, id)
            assertNull(item.shelfDays, id)
            assertTrue(isJewelry(id), id)
            assertFalse(id in Wholesale.goods(Balance.DEFAULT), id)
            assertFalse(id in Balance.DEFAULT.villageDemand, id)
            assertIs<Rejection.NotTraded>(
                farmer(clock = Clock.at(6, 0)).withItem(id).refused(Action.SellWholesale(id, 1)),
            )
        }
        assertEquals(RingTier.SIMPLE, RingTier.of(simple))
        assertEquals(RingTier.FINE, RingTier.of(fine))
        assertNull(RingTier.of(bands))
        assertFalse(isRing(bands))
    }

    @Test
    fun buyingBothRings() {
        val state = farmer()
        val bought = state.act(Action.BuyRing(RingTier.SIMPLE)).state
        assertEquals(1, bought.p().inventory.count(simple))
        assertEquals(10_000L - 3_000, bought.p().cash)
        assertEquals(-3_000L, bought.p().flowsToday[MoneyFlow.JEWELRY])
        assertEquals(state.p().clock + Balance.DEFAULT.errandCost.minutes, bought.p().clock)
        val both = bought.act(Action.BuyRing(RingTier.FINE)).state
        assertEquals(1, both.p().inventory.count(fine))
        assertEquals(10_000L - 9_000, both.p().cash)
        assertEquals(-9_000L, both.p().flowsToday[MoneyFlow.JEWELRY])
        // After inflation.
        val inflated = state.copy(priceIndexPermille = 1_100)
        assertEquals(3_300L, inflated.ringPrice(RingTier.SIMPLE))
        assertEquals(6_600L, inflated.ringPrice(RingTier.FINE))
        assertEquals(10_000L - 6_600, inflated.act(Action.BuyRing(RingTier.FINE)).state.p().cash)
    }

    @Test
    fun buyingARingRefusals() {
        val buy = Action.BuyRing(RingTier.FINE)
        assertEquals(Rejection.BlacksmithClosed, farmer(clock = Clock.at(7, 30)).refused(buy))
        assertEquals(Rejection.BlacksmithClosed, farmer(clock = Clock.at(16, 55)).refused(buy))
        assertNull(farmer(clock = Clock.at(16, 50)).refused(buy))
        assertEquals(Rejection.NotEnoughCash(6_000, 5_999), farmer(cash = 5_999).refused(buy))
    }

    @Test
    fun makingARing() {
        val state = farmer().withMining(5).withItem(ItemIds.SILVER_BAR, 2).withItem(ItemIds.AMETHYST)
        val made = state.act(Action.MakeRing).state
        assertEquals(1, made.p().inventory.count(simple))
        assertEquals(1, made.p().inventory.count(ItemIds.SILVER_BAR))
        assertEquals(0, made.p().inventory.count(ItemIds.AMETHYST))
        assertEquals(10_000L - 300, made.p().cash)
        assertEquals(-300L, made.p().flowsToday[MoneyFlow.JEWELRY])
        assertEquals(Clock.at(9, 30), made.p().clock)
        assertEquals(state.p().stamina, made.p().stamina)
    }

    @Test
    fun makingARingRefusals() {
        val ready = farmer().withMining(5).withItem(ItemIds.SILVER_BAR).withItem(ItemIds.AMETHYST)
        assertEquals(
            Rejection.SkillTooLow(Skill.MINING, 5),
            farmer().withMining(4).withItem(ItemIds.SILVER_BAR).withItem(ItemIds.AMETHYST).refused(Action.MakeRing),
        )
        assertEquals(
            Rejection.NotEnoughGoods(ItemIds.SILVER_BAR, 0),
            farmer().withMining(5).withItem(ItemIds.AMETHYST).refused(Action.MakeRing),
        )
        assertEquals(
            Rejection.NotEnoughGoods(ItemIds.AMETHYST, 0),
            farmer().withMining(5).withItem(ItemIds.SILVER_BAR).refused(Action.MakeRing),
        )
        assertEquals(
            Rejection.NotEnoughCash(300, 299),
            ready.withPlayer {
                it.copy(cash = 299)
            }.refused(Action.MakeRing),
        )
        assertEquals(
            Rejection.BlacksmithClosed,
            ready.withPlayer { it.copy(clock = Clock.at(7, 59)) }.refused(Action.MakeRing),
        )
        // The 30 minutes end by the forge's closing.
        assertEquals(
            Rejection.BlacksmithClosed,
            ready.withPlayer { it.copy(clock = Clock.at(16, 31)) }.refused(Action.MakeRing),
        )
        assertNull(ready.withPlayer { it.copy(clock = Clock.at(16, 30)) }.refused(Action.MakeRing))
    }

    @Test
    fun makingTheBands() {
        val state = farmer().withMining(5).withItem(ItemIds.SILVER_BAR, 2)
        val made = state.act(Action.MakeBands).state
        assertEquals(1, made.p().inventory.count(bands))
        assertEquals(0, made.p().inventory.count(ItemIds.SILVER_BAR))
        assertEquals(10_000L - 200, made.p().cash)
        assertEquals(-200L, made.p().flowsToday[MoneyFlow.JEWELRY])
        assertEquals(Clock.at(9, 30), made.p().clock)
        // Refusals: the level, two bars, the cash and the hours.
        assertEquals(
            Rejection.SkillTooLow(Skill.MINING, 5),
            farmer().withMining(4).withItem(ItemIds.SILVER_BAR, 2).refused(Action.MakeBands),
        )
        assertEquals(
            Rejection.NotEnoughGoods(ItemIds.SILVER_BAR, 1),
            farmer().withMining(5).withItem(ItemIds.SILVER_BAR).refused(Action.MakeBands),
        )
        assertEquals(
            Rejection.NotEnoughCash(200, 199),
            state.withPlayer {
                it.copy(cash = 199)
            }.refused(Action.MakeBands),
        )
        assertEquals(
            Rejection.BlacksmithClosed,
            state.withPlayer { it.copy(clock = Clock.at(16, 31)) }.refused(Action.MakeBands),
        )
    }

    @Test
    fun orderingTheBands() {
        val state = farmer()
        val ordered = state.act(Action.OrderBands).state
        assertEquals(10_000L - 2_500, ordered.p().cash)
        assertEquals(-2_500L, ordered.p().flowsToday[MoneyFlow.JEWELRY])
        assertEquals(3, ordered.p().bandsOrder)
        assertEquals(0, ordered.p().inventory.count(bands))
        assertEquals(state.p().clock + Balance.DEFAULT.errandCost.minutes, ordered.p().clock)
        // One order at a time.
        assertEquals(Rejection.BandsOrdered, ordered.refused(Action.OrderBands))
        // In the bag the next morning; then another order may follow.
        val morning = ordered.act(Action.Sleep).state
        assertEquals(GameDate(4), morning.date)
        assertEquals(1, morning.p().inventory.count(bands))
        assertNull(morning.p().bandsOrder)
        val again = morning.withPlayer { it.copy(clock = Clock.at(9, 0)) }
        assertNull(again.refused(Action.OrderBands))
    }

    @Test
    fun orderingTheBandsRefusals() {
        assertEquals(Rejection.BlacksmithClosed, farmer(clock = Clock.at(7, 30)).refused(Action.OrderBands))
        assertEquals(Rejection.NotEnoughCash(2_500, 2_499), farmer(cash = 2_499).refused(Action.OrderBands))
        // Anyone may order: no Mining level needed.
        assertNull(farmer().withMining(1).refused(Action.OrderBands))
    }

    @Test
    fun aRingToThePartnerAtTenHeartsProposes() {
        val state = farmer().dating("ivy").withPoints("ivy", 1_000).withItem(fine)
        val outcome = state.act(Action.GiveGift("ivy", fine))
        val gift = assertNotNull(outcome.gift)
        assertTrue(gift.proposed)
        assertTrue(gift.courting)
        assertEquals(GiftReaction.LOVED, gift.reaction)
        assertEquals(Engagement("ivy", RingTier.FINE, since = GameDate(3)), outcome.state.p().engaged)
        assertEquals("ivy", outcome.state.p().partner?.villagerId)
        assertEquals(0, outcome.state.p().inventory.count(fine))
        // A simple ring proposes too.
        val simpleOutcome = farmer().dating("ivy").withPoints("ivy", 1_000).withItem(simple)
            .act(Action.GiveGift("ivy", simple))
        assertEquals(RingTier.SIMPLE, simpleOutcome.state.p().engaged?.ring)
    }

    @Test
    fun theProposalsGiftPointsAreTheCourtingGifts() {
        // At 9 hearts and 99 points the ring is a courting gift (loved 80 × 150% = 120), no proposal.
        val outcome = farmer().dating("ivy").withPoints("ivy", 999).withItem(simple).act(Action.GiveGift("ivy", simple))
        val gift = assertNotNull(outcome.gift)
        assertFalse(gift.proposed)
        assertTrue(gift.courting)
        assertEquals(1, gift.pointsChange) // capped at 1,000
        assertNull(outcome.state.p().engaged)
        assertEquals(0, outcome.state.p().inventory.count(simple))
        // Points are counted before the gift: reaching 10 hearts with it doesn't propose.
        assertEquals(10, gift.heartsAfter)
    }

    @Test
    fun atNineHeartsARingIsJustAGift() {
        val outcome = farmer().dating("ivy").withPoints("ivy", 850).withItem(fine).act(Action.GiveGift("ivy", fine))
        val gift = assertNotNull(outcome.gift)
        assertFalse(gift.proposed)
        assertEquals(120, gift.pointsChange)
        assertNull(outcome.state.p().engaged)
    }

    @Test
    fun aRingToSomeoneElseIsAGift() {
        // Dating Ivy: a ring to Dante at 10 hearts is a kind no (the CTL-899 ask-out rule), nothing taken.
        val state = farmer().dating("ivy").withPoints("dante", 1_000).withPoints("ivy", 1_000).withItem(fine)
        assertEquals(
            Rejection.DatingSomeoneElse("dante", playerDates = "ivy"),
            state.refused(Action.GiveGift("dante", fine)),
        )
        // To a villager who isn't a candidate: a liked gift, no proposal.
        val teddy = farmer().dating("ivy").withPoints("teddy", 1_000).withItem(fine).act(Action.GiveGift("teddy", fine))
        assertFalse(assertNotNull(teddy.gift).proposed)
        assertEquals(GiftReaction.LIKED, teddy.gift?.reaction)
        assertNull(teddy.state.p().engaged)
        // Single, to a candidate below 8 hearts: a loved gift, no proposal.
        val single = farmer().withPoints("ivy", 500).withItem(fine).act(Action.GiveGift("ivy", fine))
        assertFalse(assertNotNull(single.gift).proposed)
        assertEquals(GiftReaction.LOVED, single.gift?.reaction)
        assertNull(single.state.p().partner)
        assertNull(single.state.p().engaged)
    }

    @Test
    fun anEngagedPlayerDoesntProposeAgainAndStillDates() {
        val engaged = farmer().dating("ivy").withPoints("ivy", 1_000)
            .withPlayer { it.copy(engaged = Engagement("ivy", RingTier.SIMPLE, GameDate(2))) }
            .withItem(fine)
        val outcome = engaged.act(Action.GiveGift("ivy", fine))
        assertFalse(assertNotNull(outcome.gift).proposed)
        assertEquals(Engagement("ivy", RingTier.SIMPLE, GameDate(2)), outcome.state.p().engaged)
        // GoOnDate keeps working.
        val evening = engaged.withPlayer { it.copy(clock = Clock.at(18, 0)) }
        assertNull(evening.refused(Action.GoOnDate("ivy", DatePlace.PLAZA_STROLL, listOf(0, 0))))
    }

    @Test
    fun breakingUpFromDating() {
        val state = farmer().dating("ivy").withPoints("ivy", 900)
        val after = state.act(Action.BreakUp).state
        assertNull(after.p().partner)
        assertNull(after.p().engaged)
        assertEquals(900, after.p().friendshipWith("ivy").points)
        assertEquals(state.p().clock, after.p().clock)
        assertEquals(Rejection.NoPartner, after.refused(Action.BreakUp))
        assertEquals(Rejection.NoPartner, farmer().refused(Action.BreakUp))
    }

    @Test
    fun breakingUpFromAnEngagement() {
        val engaged = farmer().dating("ivy").withPoints("ivy", 1_000).withItem(fine)
            .act(Action.GiveGift("ivy", fine)).state
        assertNotNull(engaged.p().engaged)
        val after = engaged.act(Action.BreakUp).state
        assertNull(after.p().partner)
        assertNull(after.p().engaged)
        // Nothing lost, and the ring isn't returned.
        assertEquals(1_000, after.p().friendshipWith("ivy").points)
        assertEquals(0, after.p().inventory.count(fine))
        assertEquals(engaged.p().cash, after.p().cash)
    }

    @Test
    fun ringsAndTheEngagementSurviveASave() {
        val state = farmer().dating("ivy").withPoints("ivy", 1_000).withItem(fine)
            .act(Action.GiveGift("ivy", fine)).state
            .act(Action.OrderBands).state
            .copy(tunables = Balance.DEFAULT.copy(relationships = t.copy(fineRingPesos = 7_000)))
        assertNotNull(state.p().engaged)
        assertEquals(3, state.p().bandsOrder)
        assertEquals(DecodeResult.Ok(state, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(state)))
    }

    @Test
    fun aVersion31SaveLoadsWithNobodyEngaged() {
        assertEquals(46, SaveCodec.CURRENT_VERSION)
        val state = farmer().dating("ivy")
        val text = SaveCodec.encode(state).replace("\"version\":${SaveCodec.CURRENT_VERSION}", "\"version\":31")
        val result = assertIs<DecodeResult.Ok>(SaveCodec.decode(text))
        assertEquals(31, result.fromVersion)
        assertNull(result.state.p().engaged)
        assertNull(result.state.p().bandsOrder)
        assertEquals(state, result.state)
        // A v31 relationships block without the ring numbers gets the defaults.
        val old = SaveCodec.encode(state)
            .replace(Regex("\"relationships\":\\{[^}]*\\}"), "\"relationships\":{\"askOutHearts\":8}")
            .replace("\"version\":${SaveCodec.CURRENT_VERSION}", "\"version\":31")
        assertEquals(
            RelationshipTunables(),
            assertIs<DecodeResult.Ok>(SaveCodec.decode(old)).state.tunables.relationships,
        )
    }
}
