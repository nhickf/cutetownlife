package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.ItemCategory
import com.creativegrpcx.cutetownlife.core.model.Villagers
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** CTL-899: the friendship bracelet, asking out, the courting gift and dates. */
class DatingTest {
    private val t = Balance.DEFAULT.relationships
    private val bracelet = ItemIds.FRIENDSHIP_BRACELET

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
    private fun farmer(clock: Clock = Clock.at(9, 0), cash: Long = 2_000) =
        GameState.newFarmer(seed = 1).noStorms().copy(date = GameDate(3)).withPlayer {
            it.copy(clock = clock, cash = cash)
        }

    private fun GameState.withPoints(villager: String, points: Int, id: String = "p1") = withPlayer(id) {
        it.copy(friendship = it.friendship + (villager to Friendship(points = points, met = true)))
    }

    private fun GameState.withBracelets(n: Long = 1, id: String = "p1") =
        withPlayer(id) { it.copy(inventory = it.inventory.add(bracelet, n, date)) }

    private fun GameState.dating(villager: String, id: String = "p1") =
        withPlayer(id) { it.copy(partner = Partner(villager, since = GameDate(1))) }

    private fun GameState.withMining(level: Int) = withPlayer {
        it.copy(skillMilliXp = it.skillMilliXp + (Skill.MINING to Balance.XP_FOR_LEVEL[level - 1] * 1_000))
    }

    /** Two players: p1 (the farmer) and p2, a second human. */
    private fun twoPlayers(): GameState {
        val state = farmer()
        return state.copy(players = state.players + state.p().copy(id = "p2", name = "Ana"))
    }

    @Test
    fun theDefaults() {
        assertEquals(8, t.askOutHearts)
        assertEquals(150, t.courtingGiftPercent)
        assertEquals(80, t.datePoints)
        assertEquals(120, t.dateMinutes)
        assertEquals(18, t.dateStartHour)
        assertEquals(21, t.dateEndHour)
        assertEquals(190L, t.dinnerPesos)
        assertEquals(250L, t.braceletPesos)
        assertEquals(60L, t.braceletThreadPesos)
        assertEquals(10, t.braceletMinutes)
        assertEquals(2, t.braceletMiningLevel)
        // Still room in Tunables' constructor: the numbers are nested in relationships.
        assertEquals(4, Tunables.CONSTRUCTOR_SLOTS_LEFT) // CTL-915, CTL-926, CTL-932 and CTL-941 took one each
    }

    @Test
    fun theBraceletIsJewelryKeptForeverAndNeverTraded() {
        val item = Catalog.item(bracelet)
        assertEquals(ItemCategory.JEWELRY, item.category)
        assertEquals(250, item.basePrice)
        assertNull(item.shelfDays)
        assertTrue(isJewelry(bracelet))
        assertFalse(isJewelry(ItemIds.QUARTZ))
        assertFalse(cantGive(bracelet))
        // Not in the village demand: neither the market nor the board trades it, and households never buy it.
        assertFalse(bracelet in Wholesale.goods(Balance.DEFAULT))
        assertFalse(bracelet in Balance.DEFAULT.villageDemand)
        val state = farmer(clock = Clock.at(6, 0)).withBracelets()
        assertIs<Rejection.NotTraded>(state.refused(Action.SellWholesale(bracelet, 1)))
    }

    @Test
    fun buyingTheBracelet() {
        val state = farmer()
        val bought = state.act(Action.BuyBracelet).state
        assertEquals(1, bought.p().inventory.count(bracelet))
        assertEquals(2_000L - 250, bought.p().cash)
        assertEquals(-250L, bought.p().flowsToday[MoneyFlow.JEWELRY])
        assertEquals(FlowClass.SINK, MoneyFlow.JEWELRY.flowClass)
        assertEquals(state.p().clock + Balance.DEFAULT.errandCost.minutes, bought.p().clock)
        // After inflation.
        val inflated = state.copy(priceIndexPermille = 1_100)
        assertEquals(275L, inflated.braceletPrice())
        assertEquals(2_000L - 275, inflated.act(Action.BuyBracelet).state.p().cash)
    }

    @Test
    fun buyingTheBraceletRefusals() {
        assertEquals(Rejection.BlacksmithClosed, farmer(clock = Clock.at(7, 30)).refused(Action.BuyBracelet))
        assertEquals(Rejection.BlacksmithClosed, farmer(clock = Clock.at(16, 55)).refused(Action.BuyBracelet))
        assertNull(farmer(clock = Clock.at(16, 50)).refused(Action.BuyBracelet))
        assertEquals(Rejection.NotEnoughCash(250, 249), farmer(cash = 249).refused(Action.BuyBracelet))
    }

    @Test
    fun makingTheBracelet() {
        val state = farmer().withMining(2).withPlayer {
            it.copy(inventory = it.inventory.add(ItemIds.QUARTZ, 2, GameDate(3)))
        }
        val made = state.act(Action.MakeBracelet).state
        assertEquals(1, made.p().inventory.count(bracelet))
        assertEquals(1, made.p().inventory.count(ItemIds.QUARTZ))
        assertEquals(2_000L - 60, made.p().cash)
        assertEquals(-60L, made.p().flowsToday[MoneyFlow.JEWELRY])
        assertEquals(state.p().clock + 10, made.p().clock)
        assertEquals(state.p().stamina, made.p().stamina)
    }

    @Test
    fun makingTheBraceletRefusals() {
        val ready = farmer().withMining(2).withPlayer {
            it.copy(inventory = it.inventory.add(ItemIds.QUARTZ, 1, GameDate(3)))
        }
        assertEquals(
            Rejection.SkillTooLow(Skill.MINING, 2),
            ready.withMining(1).refused(Action.MakeBracelet),
        )
        assertEquals(
            Rejection.NotEnoughGoods(ItemIds.QUARTZ, 0),
            farmer().withMining(2).refused(Action.MakeBracelet),
        )
        assertEquals(
            Rejection.NotEnoughCash(60, 59),
            ready.withPlayer {
                it.copy(cash = 59)
            }.refused(Action.MakeBracelet),
        )
        assertEquals(
            Rejection.BlacksmithClosed,
            ready.withPlayer {
                it.copy(clock = Clock.at(7, 59))
            }.refused(Action.MakeBracelet),
        )
        assertEquals(
            Rejection.BlacksmithClosed,
            ready.withPlayer {
                it.copy(clock = Clock.at(16, 51))
            }.refused(Action.MakeBracelet),
        )
        assertNull(ready.withPlayer { it.copy(clock = Clock.at(16, 50)) }.refused(Action.MakeBracelet))
    }

    @Test
    fun jewelryIsLovedByTheCandidatesAndLikedByTheRest() {
        Villagers.ROMANCE.forEach { assertEquals(GiftReaction.LOVED, reactionTo(it, bracelet), it.id) }
        Villagers.ALL.filter { it.present && it !in Villagers.ROMANCE }.forEach {
            assertEquals(GiftReaction.LIKED, reactionTo(it, bracelet), it.id)
        }
    }

    @Test
    fun belowEightHeartsJewelryIsALovedGift() {
        val state = farmer().withPoints("ivy", 799).withBracelets()
        val outcome = state.act(Action.GiveGift("ivy", bracelet))
        val gift = assertNotNull(outcome.gift)
        assertFalse(gift.askedOut)
        assertEquals(GiftReaction.LOVED, gift.reaction)
        assertEquals(80, gift.pointsChange)
        assertNull(outcome.state.p().partner)
        assertEquals(0, outcome.state.p().inventory.count(bracelet))
    }

    @Test
    fun atEightHeartsJewelryAsksOutAndTheyAgree() {
        val state = farmer().withPoints("ivy", 800).withBracelets()
        val outcome = state.act(Action.GiveGift("ivy", bracelet))
        val gift = assertNotNull(outcome.gift)
        assertTrue(gift.askedOut)
        assertFalse(gift.courting)
        assertEquals(80, gift.pointsChange)
        assertEquals(Partner("ivy", since = GameDate(3)), outcome.state.p().partner)
        assertEquals(0, outcome.state.p().inventory.count(bracelet))
        assertEquals(3, outcome.state.p().friendshipWith("ivy").giftedOn)
    }

    @Test
    fun jewelryToAVillagerWhoIsntACandidateNeverAsks() {
        val outcome = farmer().withPoints("teddy", 900).withBracelets().act(Action.GiveGift("teddy", bracelet))
        assertFalse(assertNotNull(outcome.gift).askedOut)
        assertEquals(GiftReaction.LIKED, outcome.gift?.reaction)
        assertNull(outcome.state.p().partner)
    }

    @Test
    fun otherGiftsAtEightHeartsNeverAsk() {
        val state = farmer().withPoints("ivy", 800)
            .withPlayer { it.copy(inventory = it.inventory.add(ItemIds.CHICKEN_SOUP, 1, GameDate(3))) }
        val outcome = state.act(Action.GiveGift("ivy", ItemIds.CHICKEN_SOUP))
        assertFalse(assertNotNull(outcome.gift).askedOut)
        assertNull(outcome.state.p().partner)
    }

    @Test
    fun aKindNoWhenThePlayerDatesSomeoneElse() {
        val state = farmer().withPoints("ivy", 800).withBracelets().dating("dante")
        assertEquals(
            Rejection.DatingSomeoneElse("ivy", playerDates = "dante"),
            state.refused(Action.GiveGift("ivy", bracelet)),
        )
        // The bracelet stays, no points, and the day's gift to Ivy is still free (a refusal leaves the state).
        val other = state.withPlayer { it.copy(inventory = it.inventory.add(ItemIds.EGG, 1, GameDate(3))) }
        assertNull(other.refused(Action.GiveGift("ivy", ItemIds.EGG)))
    }

    @Test
    fun aKindNoWhenTheVillagerDatesAnotherPlayer() {
        val state = twoPlayers().dating("ivy", id = "p2").withPoints("ivy", 900).withBracelets()
        assertEquals(
            Rejection.DatingSomeoneElse("ivy", playerDates = null),
            state.refused(Action.GiveGift("ivy", bracelet)),
        )
        assertEquals("p2", state.datedBy("ivy")?.id)
        assertNull(state.datedBy("ivy", except = "p2"))
    }

    @Test
    fun anAiNeighbourNeverDates() {
        val state = twoPlayers().withPlayer("p2") { it.copy(human = false, difficulty = Difficulty.NORMAL) }
            .withPoints("ivy", 900, id = "p2").withBracelets(id = "p2")
        val outcome = state.act(Action.GiveGift("ivy", bracelet), id = "p2")
        assertFalse(assertNotNull(outcome.gift).askedOut)
        assertNull(outcome.state.p("p2").partner)
    }

    @Test
    fun theCourtingGift() {
        val state = farmer().withPoints("ivy", 500).withBracelets().dating("ivy")
        val outcome = state.act(Action.GiveGift("ivy", bracelet))
        val gift = assertNotNull(outcome.gift)
        assertTrue(gift.courting)
        assertFalse(gift.askedOut)
        assertEquals(80 * 150 / 100, gift.pointsChange)
        // Only jewelry courts: a loved dish is the usual 80.
        val soup = farmer().withPoints("ivy", 500).dating("ivy")
            .withPlayer { it.copy(inventory = it.inventory.add(ItemIds.CHICKEN_SOUP, 1, GameDate(3))) }
        assertEquals(80, soup.act(Action.GiveGift("ivy", ItemIds.CHICKEN_SOUP)).gift?.pointsChange)
    }

    // --- Dates ---

    private fun dateReady(villager: String = "ivy", clock: Clock = Clock.at(18, 0), cash: Long = 2_000) =
        farmer(clock = clock, cash = cash).withPoints(villager, 800).dating(villager)

    private fun GameState.replies(better: Int, villager: String = "ivy", place: DatePlace): List<Int> =
        dateBetter("p1", villager, place).mapIndexed { i, b -> if (i < better) b else 1 - b }

    @Test
    fun aDateAtTheRiverside() {
        val state = dateReady()
        val place = DatePlace.RIVERSIDE_SUNSET
        val outcome = state.act(Action.GoOnDate("ivy", place, state.replies(2, place = place)))
        val date = assertNotNull(outcome.date)
        assertEquals(80 + 2 * 30, date.pointsChange)
        assertEquals(2, date.betterReplies)
        assertEquals(8, date.heartsBefore)
        assertEquals(9, date.heartsAfter)
        assertEquals(0L, date.paid)
        val after = outcome.state.p()
        assertEquals(Clock.at(20, 0), after.clock)
        assertEquals(state.p().stamina, after.stamina)
        assertEquals(state.p().cash, after.cash)
        assertEquals(GameDate(3), after.partner?.lastDate)
        assertEquals(800 + 140, after.friendshipWith("ivy").points)
    }

    @Test
    fun pointsForZeroOneOrTwoBetterReplies() {
        val place = DatePlace.PLAZA_STROLL
        (0..2).forEach { better ->
            val state = dateReady()
            val date = state.act(Action.GoOnDate("ivy", place, state.replies(better, place = place))).date
            assertEquals(80 + 30 * better, date?.pointsChange, "$better")
            assertEquals(better, date?.betterReplies)
        }
    }

    @Test
    fun theCapApplies() {
        val state = farmer(clock = Clock.at(18, 0)).withPoints("ivy", 990).dating("ivy")
        val place = DatePlace.PLAZA_STROLL
        val date = assertNotNull(state.act(Action.GoOnDate("ivy", place, state.replies(2, place = place))).date)
        assertEquals(10, date.pointsChange)
        assertEquals(
            1_000,
            state.act(Action.GoOnDate("ivy", place, listOf(0, 0))).state.p().friendshipWith("ivy").points,
        )
    }

    @Test
    fun dinnerCostsMoneyAndIsAMeal() {
        val state = dateReady(clock = Clock.at(18, 30))
        val place = DatePlace.EATERY_DINNER
        val outcome = state.act(Action.GoOnDate("ivy", place, listOf(0, 1)))
        val after = outcome.state.p()
        assertEquals(2_000L - 190, after.cash)
        assertEquals(-190L, after.flowsToday[MoneyFlow.MEALS])
        assertEquals(state.p().mealsToday + 1, after.mealsToday)
        assertEquals(190L, outcome.date?.paid)
        // After inflation.
        val inflated = state.copy(priceIndexPermille = 1_100)
        assertEquals(209L, inflated.dinnerPrice())
        assertEquals(2_000L - 209, inflated.act(Action.GoOnDate("ivy", place, listOf(0, 1))).state.p().cash)
    }

    @Test
    fun theDateRefusals() {
        val ok = listOf(0, 1)
        val place = DatePlace.RIVERSIDE_SUNSET
        // Not dating them (single, or dating another).
        assertEquals(
            Rejection.NotDating("ivy"),
            farmer(clock = Clock.at(18, 0)).refused(Action.GoOnDate("ivy", place, ok)),
        )
        assertEquals(Rejection.NotDating("dante"), dateReady().refused(Action.GoOnDate("dante", place, ok)))
        // The window: from 18:00, starting before 21:00.
        assertEquals(
            Rejection.TooEarlyForDate(Clock.at(18, 0)),
            dateReady(clock = Clock.at(17, 59)).refused(Action.GoOnDate("ivy", place, ok)),
        )
        assertEquals(
            Rejection.TooLateForDate(Clock.at(21, 0)),
            dateReady(clock = Clock.at(21, 0)).refused(Action.GoOnDate("ivy", place, ok)),
        )
        assertNull(dateReady(clock = Clock.at(20, 59)).refused(Action.GoOnDate("ivy", place, ok)))
        // The clock rule of every action: a date can't run past 02:00.
        val night = dateReady(clock = Clock.at(20, 0)).copy(
            tunables = Balance.DEFAULT.copy(
                stormTenthsPerSeason = emptyMap(),
                relationships = t.copy(dateMinutes = 400),
            ),
        )
        assertIs<Rejection.TooLate>(night.refused(Action.GoOnDate("ivy", place, ok)))
        // One a day.
        val dated = dateReady().act(Action.GoOnDate("ivy", place, ok)).state
        assertEquals(Rejection.DateToday, dated.refused(Action.GoOnDate("ivy", DatePlace.PLAZA_STROLL, ok)))
        // Not enough cash for dinner; the eatery's hours.
        assertEquals(
            Rejection.NotEnoughCash(190, 189),
            dateReady(cash = 189).refused(Action.GoOnDate("ivy", DatePlace.EATERY_DINNER, ok)),
        )
        assertNull(dateReady(cash = 189).refused(Action.GoOnDate("ivy", place, ok)))
        assertEquals(
            Rejection.EateryClosed,
            dateReady(clock = Clock.at(20, 55)).refused(Action.GoOnDate("ivy", DatePlace.EATERY_DINNER, ok)),
        )
        // The replies: one 0/1 a beat.
        listOf(listOf(0), listOf(0, 1, 0), listOf(0, 2)).forEach {
            assertEquals(Rejection.InvalidReplies(2), dateReady().refused(Action.GoOnDate("ivy", place, it)), "$it")
        }
    }

    @Test
    fun notFreeWhileAtTheirPost() {
        // With an earlier window (a what-if), Raf at the bridge until 18:00 isn't free; Mika has no post.
        val early = t.copy(dateStartHour = 9)
        fun at(villager: String, clock: Clock) = dateReady(villager, clock = clock)
            .copy(tunables = Balance.DEFAULT.copy(stormTenthsPerSeason = emptyMap(), relationships = early))
        val place = DatePlace.PLAZA_STROLL
        assertEquals(
            Rejection.NotFree("raf", Clock.at(18, 0)),
            at("raf", Clock.at(17, 0)).refused(Action.GoOnDate("raf", place, listOf(0, 0))),
        )
        assertNull(at("mika", Clock.at(10, 0)).refused(Action.GoOnDate("mika", place, listOf(0, 0))))
        assertTrue(freeForDate("ivy", Clock.at(17, 0)))
        assertFalse(freeForDate("ivy", Clock.at(16, 59)))
        // Every candidate is free once the default window opens.
        Villagers.ROMANCE.forEach { assertTrue(freeForDate(it.id, t.dateStarts), it.id) }
        assertEquals(Villagers.ROMANCE.map { it.id }.toSet() - "mika", ROMANCE_POST_UNTIL.keys)
    }

    @Test
    fun aNewDayAllowsAnotherDate() {
        val dated = dateReady().act(Action.GoOnDate("ivy", DatePlace.PLAZA_STROLL, listOf(0, 0))).state
        val tomorrow = dated.copy(date = GameDate(4))
        assertNull(tomorrow.refused(Action.GoOnDate("ivy", DatePlace.PLAZA_STROLL, listOf(0, 0))))
    }

    @Test
    fun theRollsOwnStream() {
        val a = dateBetter(7, 3, "p1", "ivy", DatePlace.RIVERSIDE_SUNSET)
        assertEquals(a, dateBetter(7, 3, "p1", "ivy", DatePlace.RIVERSIDE_SUNSET))
        assertEquals(2, a.size)
        assertTrue(a.all { it == 0 || it == 1 })
        // Spread across days: not one fixed answer.
        val rolls = (1..40).map { dateBetter(7, it, "p1", "ivy", DatePlace.RIVERSIDE_SUNSET) }.toSet()
        assertEquals(4, rolls.size)
        // The state's roll reads only the world seed, the day, the player, the villager and the place.
        val state = twoPlayers().dating("ivy").dating("raf", id = "p2").withPlayer { it.copy(clock = Clock.at(18, 0)) }
            .withPlayer("p2") { it.copy(clock = Clock.at(18, 0)) }
        val before = state.dateBetter("p1", "ivy", DatePlace.PLAZA_STROLL)
        assertEquals(dateBetter(state.worldSeed, 3, "p1", "ivy", DatePlace.PLAZA_STROLL), before)
        // Another player's date doesn't move it, nor the game's shared stream.
        val after = state.act(Action.GoOnDate("raf", DatePlace.PLAZA_STROLL, listOf(0, 0)), id = "p2").state
        assertEquals(before, after.dateBetter("p1", "ivy", DatePlace.PLAZA_STROLL))
        val dated = after.act(Action.GoOnDate("ivy", DatePlace.PLAZA_STROLL, listOf(0, 0))).state
        assertEquals(state.rngState, dated.rngState)
    }

    @Test
    fun datingSurvivesASave() {
        val state = dateReady().act(Action.GoOnDate("ivy", DatePlace.PLAZA_STROLL, listOf(0, 0))).state
            .copy(tunables = Balance.DEFAULT.copy(relationships = t.copy(datePoints = 90)))
        assertNotNull(state.p().partner?.lastDate)
        assertEquals(DecodeResult.Ok(state, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(state)))
    }

    @Test
    fun aVersion30SaveLoadsWithNobodyDating() {
        assertEquals(46, SaveCodec.CURRENT_VERSION)
        val state = farmer()
        val text = SaveCodec.encode(state).replace("\"version\":${SaveCodec.CURRENT_VERSION}", "\"version\":30")
        val result = assertIs<DecodeResult.Ok>(SaveCodec.decode(text))
        assertEquals(30, result.fromVersion)
        assertNull(result.state.p().partner)
        assertEquals(RelationshipTunables(), result.state.tunables.relationships)
        assertEquals(state, result.state)
    }

    @Test
    fun theOldRelationshipTunablesGetTheNewDefaults() {
        val state = farmer()
        val text = SaveCodec.encode(state)
        // A v30 save's relationships block has only the heart event numbers.
        val old = text.replace(Regex("\"relationships\":\\{[^}]*\\}"), "\"relationships\":{\"heartEventMinutes\":30}")
            .replace("\"version\":${SaveCodec.CURRENT_VERSION}", "\"version\":30")
        val result = assertIs<DecodeResult.Ok>(SaveCodec.decode(old))
        assertEquals(RelationshipTunables(), result.state.tunables.relationships)
        assertNotEquals(0, result.state.tunables.relationships.datePoints)
    }
}
