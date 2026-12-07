package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.CHICKEN_MEAT
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.CORN
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.EGG
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.PORK
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AnimalsTest {
    private val GameState.player: Player get() = players.single()

    private fun GameState.withPlayer(change: (Player) -> Player) = copy(players = listOf(change(player)))

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, action)
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    /** A butcher with a permit, plenty of feed and an empty coop (without the starting hens). */
    private val butcher = GameState.newButcher(seed = 1)
        .withPlayer { it.copy(livestockPermit = true, feedGrams = 100_000, animals = emptyList()) }

    private fun eggsLaidOn(state: GameState): List<GameDate> =
        state.player.inventory.batches[EGG].orEmpty().map { it.acquiredOn }

    /** Plays [days] days, feeding every day except [skip], and returns the state after the last night. */
    private fun play(start: GameState, days: Int, skip: Set<Int> = emptySet()): GameState {
        var state = start
        repeat(days) {
            if (state.date.day !in skip) state = state.act(Action.FeedAnimals)
            state = state.act(Action.Sleep)
        }
        return state
    }

    @Test
    fun aButcherStartsWithACoopAPenAMeatStallThePermitAnd9000() {
        val player = GameState.newButcher(seed = 1).player
        assertEquals(9_000, player.cash)
        assertEquals(Role.BUTCHER, player.role)
        assertEquals(8, player.coopCapacity)
        assertEquals(4, player.penCapacity)
        assertEquals(Stall(), player.stall)
        assertTrue(player.livestockPermit)
        assertEquals(0, player.permitsBought)
    }

    @Test
    fun aNewButcherStartsWithTwoLayingHensAndHasEggsToSellOnDayTwo() {
        // Design Review M11: adult hens, so fed on day 1 they lay that night.
        val start = GameState.newButcher(seed = 1)
        assertEquals(2, start.player.animals.size)
        assertTrue(start.player.animals.all { it.kind == AnimalKind.CHICKEN && it.grown(start.tunables) })
        assertEquals(listOf(1, 2), start.player.animals.map { it.id })
        val dayTwo = start.act(Action.BuyFeed(1)).act(Action.FeedAnimals).act(Action.Sleep)
        assertEquals(GameDate(2), dayTwo.date)
        assertEquals(2, dayTwo.player.inventory[EGG])
        // A chick bought next gets the next id; the hens take 2 of the coop's 8 places.
        assertEquals(3, dayTwo.act(Action.BuyAnimal(AnimalKind.CHICKEN)).player.animals.last().id)
        assertEquals(
            0,
            GameState.newButcher(
                seed = 1,
                Balance.DEFAULT.copy(livestock = LivestockTunables(butcherStartingHens = 0)),
            ).player.animals.size,
        )
    }

    @Test
    fun aNewSoloButcherHoldsThePermitOnDayOneAndPaidNothingForIt() {
        val butcher = GameState.newSolo(seed = 1, role = Role.BUTCHER).players.first()
        assertEquals(Role.BUTCHER, butcher.role)
        assertTrue(butcher.livestockPermit)
        assertEquals(9_000, butcher.cash)
        assertEquals(null, butcher.flowsToday[MoneyFlow.PERMITS])
        assertEquals(null, butcher.flowsSeason[MoneyFlow.PERMITS])
    }

    @Test
    fun onlyTheButchersCoreRoleComesWithAPermit() {
        listOf(GameState.newFarmer(seed = 1), GameState.newVendor(seed = 1), GameState.newWorker(seed = 1))
            .forEach { assertEquals(false, it.player.livestockPermit, "${it.player.role}") }
        val second = GameState.newFarmer(seed = 1).act(Action.BuyPermit)
        assertTrue(second.player.livestockPermit, "a second role still buys the permit")
    }

    @Test
    fun aChickFedEveryDayLaysItsFirstEggOnDayEight() {
        val start = butcher.act(Action.BuyAnimal(AnimalKind.CHICKEN))
        assertEquals(emptyList(), eggsLaidOn(play(start, days = 7)))
        assertEquals(listOf(GameDate(8)), eggsLaidOn(play(start, days = 8)))
        val tenDays = play(start, days = 10)
        assertEquals(3, tenDays.player.inventory[EGG]) // days 8, 9 and 10
    }

    @Test
    fun anUnfedDayDelaysTheFirstEggByOneDay() {
        val start = butcher.act(Action.BuyAnimal(AnimalKind.CHICKEN))
        assertEquals(emptyList(), eggsLaidOn(play(start, days = 8, skip = setOf(3))))
        assertEquals(listOf(GameDate(9)), eggsLaidOn(play(start, days = 9, skip = setOf(3))))
    }

    /** The butcher at Livestock 2 (100 XP), which piglets need. */
    private val livestockTwo = butcher.withPlayer { it.copy(skillMilliXp = mapOf(Skill.LIVESTOCK to 100_000L)) }

    @Test
    fun aPigFedFor21DaysButchersInto32KgOfPork() {
        val start = livestockTwo.withPlayer { it.copy(feedGrams = 0) }
            .act(Action.BuyAnimal(AnimalKind.PIG))
            .act(Action.BuyFeed(42)) // 21 days x 2 kg
        var state = play(start, days = 20)
        val pig = state.player.animals.single()
        assertEquals(Rejection.NotGrown(pig.id), reduce(state, Action.Butcher(pig.id)).rejection)

        state = play(state, days = 1).act(Action.Butcher(pig.id))
        assertEquals(32, state.player.inventory[PORK])
        assertEquals(emptyList(), state.player.animals)
        assertEquals(0, state.player.feedGrams)
    }

    @Test
    fun feedCostsTwentyFivePesosAKgAndFifteenPercentLessForTheButcher() {
        val anyone = GameState.newFarmer(seed = 1).player
        assertEquals(21L * 2 * 25, Balance.DEFAULT.feedPrice(anyone, kg = 42)) // P1,050
        assertEquals(893, Balance.DEFAULT.feedPrice(butcher.player, kg = 42)) // 1,050 x 0.85 = 892.5, rounded half up

        val bought = butcher.withPlayer { it.copy(feedGrams = 0) }.act(Action.BuyFeed(42))
        assertEquals(9_000 - 893, bought.player.cash)
        assertEquals(42_000, bought.player.feedGrams)
        assertEquals(Clock.at(5, 10), bought.player.clock)
    }

    @Test
    fun unfedAnimalsLoseHappinessAndProduceNothingButNeverDie() {
        var state = butcher.act(Action.BuyAnimal(AnimalKind.CHICKEN))
        state = play(state, days = 10) // an adult that lays
        val before = state.player.animals.single()

        state = state.act(Action.Sleep)
        assertEquals(before.happiness - 20, state.player.animals.single().happiness)
        repeat(30) { state = state.act(Action.Sleep) }
        val after = state.player.animals.single()
        assertEquals(0, after.happiness)
        assertEquals(before.fedDays, after.fedDays)
        assertTrue(eggsLaidOn(state).all { it.day <= 10 }, "no eggs after the last fed day: ${eggsLaidOn(state)}")
    }

    @Test
    fun happinessRisesOnFedDaysUpToAHundred() {
        val state = play(butcher.act(Action.BuyAnimal(AnimalKind.CHICKEN)), days = 8)
        assertEquals(100, state.player.animals.single().happiness) // 50 + 10 a day, capped
    }

    @Test
    fun aPigletNeedsLivestockLevelTwo() {
        val almost = butcher.withPlayer { it.copy(skillMilliXp = mapOf(Skill.LIVESTOCK to 99_999L)) }
        assertEquals(
            Outcome(almost, Rejection.SkillTooLow(Skill.LIVESTOCK, needed = 2)),
            reduce(almost, Action.BuyAnimal(AnimalKind.PIG)),
        )
        assertEquals(1, livestockTwo.act(Action.BuyAnimal(AnimalKind.PIG)).player.animals.size)
    }

    @Test
    fun aButcheredChickenGivesOneKgOfMeat() {
        val adult = play(butcher.act(Action.BuyAnimal(AnimalKind.CHICKEN)), days = 7)
        val chicken = adult.player.animals.single()
        val state = adult.act(Action.Butcher(chicken.id))
        assertEquals(1, state.player.inventory[CHICKEN_MEAT])
        assertEquals(adult.player.clock + 30, state.player.clock)
        assertEquals(adult.player.stamina - 10, state.player.stamina)
    }

    @Test
    fun feedingIsOneActionForEveryAnimal() {
        var state = butcher
        repeat(3) { state = state.act(Action.BuyAnimal(AnimalKind.CHICKEN)) }
        val fed = state.act(Action.FeedAnimals)
        assertTrue(fed.player.animals.all { it.fedToday })
        assertEquals(state.player.feedGrams - 3 * 200, fed.player.feedGrams)
        assertEquals(state.player.clock + 15, fed.player.clock)
        assertEquals(state.player.stamina - 5, fed.player.stamina)
    }

    @Test
    fun withNoFeedTheAnimalsEatCornAndNoFeedIsBought() {
        // CTL-881: 1 kg of corn = 2 kg of feed. A pig (2 kg) and a chicken (0.2 kg) with 0.5 kg of feed in
        // stock eat it, then 1 kg of corn (1.7 kg short, whole kilos, 2 kg of feed); the 0.3 kg left over stays.
        val start = livestockTwo.withPlayer { it.copy(feedGrams = 0) }
            .act(Action.BuyAnimal(AnimalKind.PIG))
            .act(Action.BuyAnimal(AnimalKind.CHICKEN))
            .withPlayer { it.copy(feedGrams = 500, inventory = Inventory.of(CORN to 5L)) }
        val fed = start.act(Action.FeedAnimals)
        assertTrue(fed.player.animals.all { it.fedToday })
        assertEquals(4, fed.player.inventory[CORN])
        assertEquals(300, fed.player.feedGrams)
        assertEquals(null, fed.player.flowsToday[MoneyFlow.FEED_AND_SEED])

        // A day on corn alone, no feed in stock: the night's ledger shows no feed purchase.
        val cornOnly = start.withPlayer { it.copy(feedGrams = 0) }
        val night = cornOnly.act(Action.FeedAnimals).act(Action.Sleep)
        assertEquals(1, night.player.animals.first().fedDays)
        assertEquals(null, night.lastNight!!.players.single().flows[MoneyFlow.FEED_AND_SEED])

        // The feed stock goes first: with enough feed, the corn is kept (to sell).
        val withFeed = start.withPlayer { it.copy(feedGrams = 10_000) }.act(Action.FeedAnimals)
        assertEquals(5, withFeed.player.inventory[CORN])
        assertEquals(10_000 - 2_200, withFeed.player.feedGrams)

        // Not enough feed and corn together: refused, counting the corn.
        val short = start.withPlayer { it.copy(feedGrams = 100, inventory = Inventory.of(CORN to 1L)) }
        assertEquals(
            Rejection.NotEnoughFeed(neededGrams = 2_200, availableGrams = 2_100),
            reduce(short, Action.FeedAnimals).rejection,
        )
    }

    @Test
    fun cornFeedsByTheKilo() {
        // 2.8 kg of need (a pig and four chickens, nothing in stock) takes 2 whole kg of corn (4 kg of feed, CTL-881);
        // the 1.2 kg left over goes into the stock.
        var start = livestockTwo.withPlayer { it.copy(feedGrams = 0) }.act(Action.BuyAnimal(AnimalKind.PIG))
        repeat(4) { start = start.act(Action.BuyAnimal(AnimalKind.CHICKEN)) }
        val fed = start.withPlayer { it.copy(feedGrams = 0, inventory = Inventory.of(CORN to 5L)) }
            .act(Action.FeedAnimals)
        assertEquals(3, fed.player.inventory[CORN])
        assertEquals(1_200, fed.player.feedGrams)
    }

    @Test
    fun feedStockGoesBeforeCorn() {
        // A chicken needs 200 g. With 100 g of feed and 5 kg of corn held, the stock is used up first and
        // 1 kg of corn (2,000 g, CTL-881) covers the rest; the leftover 1,900 g goes into the stock.
        val fed = butcher.act(Action.BuyAnimal(AnimalKind.CHICKEN))
            .withPlayer { it.copy(feedGrams = 100, inventory = Inventory.of(CORN to 5L)) }
            .act(Action.FeedAnimals)
        assertEquals(4, fed.player.inventory[CORN])
        assertEquals(1_900, fed.player.feedGrams)
    }

    @Test
    fun invalidAnimalActionsAreTypedRejections() {
        val withChicken = butcher.act(Action.BuyAnimal(AnimalKind.CHICKEN))
        var fullCoop = butcher
        repeat(8) { fullCoop = fullCoop.act(Action.BuyAnimal(AnimalKind.CHICKEN)) }
        val noFeed = withChicken.withPlayer { it.copy(feedGrams = 100) }
        val cases = listOf(
            GameState.newFarmer(seed = 1).withPlayer { it.copy(coopCapacity = 8) } to
                Action.BuyAnimal(AnimalKind.CHICKEN) to Rejection.NoLivestockPermit,
            butcher to Action.BuyPermit to Rejection.AlreadyHasPermit,
            fullCoop to Action.BuyAnimal(AnimalKind.CHICKEN) to Rejection.NoRoom(AnimalKind.CHICKEN, capacity = 8),
            GameState.newFarmer(seed = 1).withPlayer { it.copy(livestockPermit = true) } to
                Action.BuyAnimal(AnimalKind.CHICKEN) to Rejection.NoRoom(AnimalKind.CHICKEN, capacity = 0),
            butcher to Action.FeedAnimals to Rejection.NothingToFeed,
            withChicken.act(Action.FeedAnimals) to Action.FeedAnimals to Rejection.AlreadyFed,
            noFeed to Action.FeedAnimals to Rejection.NotEnoughFeed(neededGrams = 200, availableGrams = 100),
            withChicken to Action.Butcher(99) to Rejection.NoSuchAnimal(99),
            withChicken to Action.Butcher(1) to Rejection.NotGrown(1),
            butcher to Action.BuyFeed(0) to Rejection.InvalidQuantity(0),
            butcher.withPlayer { it.copy(cash = 100) } to Action.BuyAnimal(AnimalKind.CHICKEN) to
                Rejection.NotEnoughCash(needed = 120, available = 100),
        )
        cases.forEach { (setup, rejection) ->
            val (state, action) = setup
            assertEquals(Outcome(state, rejection), reduce(state, action), "$action")
        }
    }

    @Test
    fun aPermitCosts2500AndRenewsFor250EachSeason() {
        val state = GameState.newButcher(seed = 1).withPlayer { it.copy(livestockPermit = false) }.act(Action.BuyPermit)
        assertEquals(9_000 - 2_500, state.player.cash)
        assertTrue(state.player.livestockPermit)

        val lastDryDay = state.copy(date = GameDate(GameDate.DAYS_PER_SEASON)).withPlayer { it.copy(cash = 1_000) }
        val renewed = lastDryDay.act(Action.Sleep)
        // Renewal, stall rent and the season's land tax (CTL-407: 1% of the ₱20,800 house and tools).
        assertEquals(1_000 - 250 - 100 - 208, renewed.player.cash)

        val broke = lastDryDay.withPlayer { it.copy(cash = 0) }.act(Action.Sleep)
        assertEquals(350 + 208, broke.player.debt)
        assertEquals(1, broke.player.unpaidRentDays, "only the rent counts towards a stall suspension")
    }

    @Test
    fun eachPlayerFeedsTheirOwnAnimals() {
        val two = butcher.copy(players = butcher.players + butcher.player.copy(id = "p2", name = "Second"))
        val state = reduce(two, PlayerAction("p2", Action.BuyAnimal(AnimalKind.CHICKEN))).state
        assertEquals(0, state.players.first { it.id == "p1" }.animals.size)
        assertEquals(1, state.players.first { it.id == "p2" }.animals.size)
        assertEquals(
            Rejection.NothingToFeed,
            reduce(state, PlayerAction("p1", Action.FeedAnimals)).rejection,
        )
    }
}
