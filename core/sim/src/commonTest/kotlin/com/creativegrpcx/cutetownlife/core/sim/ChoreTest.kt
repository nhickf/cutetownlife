package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** CTL-905: the spouse's chore (asking, the 06:00 morning step, watering and feeding) and separation. */
class ChoreTest {
    private fun GameState.p(id: String = "p1"): Player = players.first { it.id == id }

    private fun GameState.withPlayer(id: String = "p1", change: (Player) -> Player) =
        copy(players = players.map { if (it.id == id) change(it) else it })

    private fun GameState.act(action: Action, id: String = "p1"): GameState {
        val outcome = reduce(this, PlayerAction(id, action))
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.refused(action: Action, id: String = "p1"): Rejection? =
        reduce(this, PlayerAction(id, action)).rejection

    /** No storms and, unless [rain], no rain: the night's weather never waters the plots. */
    private fun GameState.calm(rain: Boolean = false) = copy(
        forecast = emptyList(),
        tunables = tunables.copy(
            stormTenthsPerSeason = emptyMap(),
            rainChancePercent = Season.entries.associateWith { if (rain) 100 else 0 },
        ),
    )

    private fun growing(watered: Boolean = false) = Plot.Growing(
        ItemIds.TOMATO,
        daysGrown = 0,
        wateredToday = watered,
        daysNeeded = 100,
        yieldUnits = 10,
        regrowsLeft = 0,
    )

    private val ready = Plot.Ready(ItemIds.TOMATO, daysNeeded = 10, yieldUnits = 10, regrowsLeft = 0)

    private fun Player.married(movedIn: Boolean = true) = copy(
        spouse = Spouse("ivy", since = GameDate(1), ring = RingTier.SIMPLE, movedIn = movedIn),
        friendship = friendship + ("ivy" to Friendship(points = 1_000, met = true, married = true)),
    )

    /** A married farmer on day 3 at [clock]: two dry growing plots, one watered, one ready, one empty. */
    private fun farmer(clock: Clock = Clock.at(9, 0), rain: Boolean = false) =
        GameState.newFarmer(seed = 1).calm(rain).copy(date = GameDate(3)).withPlayer {
            it.married().copy(
                clock = clock,
                plots = listOf(growing(), growing(), growing(watered = true), ready, Plot.Empty),
            )
        }

    /** A married butcher on day 3 at [clock]: two hens and a pig, [feed] grams in the feed stock, corn in the bag. */
    private fun butcher(clock: Clock = Clock.at(9, 0), feed: Long) =
        GameState.newButcher(seed = 1).calm().copy(date = GameDate(3)).withPlayer {
            it.married().copy(
                clock = clock,
                feedGrams = feed,
                animals = it.animals + Animal(id = 3, kind = AnimalKind.PIG),
                inventory = it.inventory.add(ItemIds.CORN, 5, GameDate(3)),
            )
        }

    private val Player.can get() = tool(Tool.WATERING_CAN).condition

    @Test
    fun theDefault() {
        assertEquals(6, Balance.DEFAULT.relationships.choreHour)
        assertEquals(Clock.at(6, 0), Balance.DEFAULT.relationships.choreTime)
    }

    @Test
    fun everyRefusal() {
        val single = farmer().withPlayer { it.copy(spouse = null) }
        assertEquals(Rejection.NotMarried, single.refused(Action.SetChore(Chore.WATER_CROPS, everyDay = true)))
        assertEquals(Rejection.NotMarried, single.refused(Action.Separate))
        val notIn = farmer().withPlayer { it.married(movedIn = false) }
        assertEquals(Rejection.NotMovedIn("ivy"), notIn.refused(Action.SetChore(Chore.WATER_CROPS, everyDay = true)))
        val bare = farmer().withPlayer { it.copy(plots = listOf(Plot.Empty, Plot.Empty)) }
        assertEquals(Rejection.NoCropsToWater, bare.refused(Action.SetChore(Chore.WATER_CROPS, everyDay = true)))
        assertEquals(Rejection.NoAnimals, farmer().refused(Action.SetChore(Chore.FEED_ANIMALS, everyDay = true)))
        // A ready plot alone counts as planted.
        val readyOnly = farmer().withPlayer { it.copy(plots = listOf(ready)) }
        assertNull(readyOnly.refused(Action.SetChore(Chore.WATER_CROPS, everyDay = false)))
        // Refused leaves nothing asked.
        assertNull(bare.p().spouse!!.chore)
    }

    @Test
    fun askedAfterSixItRunsTomorrowMorning() {
        val asked = farmer().act(Action.SetChore(Chore.WATER_CROPS, everyDay = true))
        // No clock, nothing done today.
        assertEquals(Clock.at(9, 0), asked.p().clock)
        assertEquals(Chore.WATER_CROPS, asked.p().spouse!!.chore)
        assertTrue(asked.p().spouse!!.choreEveryDay)
        assertNull(asked.p().morning)
        assertFalse((asked.p().plots[0] as Plot.Growing).wateredToday)
        // At 06:00 exactly it is too late for today too.
        val atSix = farmer(clock = Clock.at(6, 0)).act(Action.SetChore(Chore.WATER_CROPS, everyDay = true))
        assertNull(atSix.p().morning)
        assertFalse((atSix.p().plots[0] as Plot.Growing).wateredToday)
    }

    @Test
    fun theMorningWatersEveryGrowingPlotWithTheCanAndNoStaminaOrXp() {
        val evening = farmer().act(Action.SetChore(Chore.WATER_CROPS, everyDay = true))
        val morning = evening.act(Action.Sleep)
        val twin = farmer().act(Action.Sleep)
        assertEquals(GameDate(4), morning.date)
        val plots = morning.p().plots
        // The three growing plots (the night dried them) are watered; the ready and empty ones are left.
        assertTrue(plots.filterIsInstance<Plot.Growing>().all { it.wateredToday })
        assertEquals(3, plots.filterIsInstance<Plot.Growing>().size)
        assertEquals(ready, plots[3])
        assertEquals(Plot.Empty, plots[4])
        assertFalse(twin.p().plots.filterIsInstance<Plot.Growing>().any { it.wateredToday })
        // The can wears as the player's would; the player's stamina, clock and XP are untouched.
        assertEquals(twin.p().can - 3 * Balance.DEFAULT.toolWearPerUse, morning.p().can)
        assertEquals(twin.p().stamina, morning.p().stamina)
        assertEquals(Clock.DAY_START, morning.p().clock)
        assertEquals(twin.p().skillMilliXp, morning.p().skillMilliXp)
        assertEquals(twin.p().actionsToday, morning.p().actionsToday)
        // The morning's result.
        assertEquals(MorningSummary(GameDate(4), ChoreResult(Chore.WATER_CROPS, done = 3)), morning.p().morning)
        assertEquals(GameDate(4), morning.p().spouse!!.choreDoneOn)
        assertNull(twin.p().morning)
    }

    @Test
    fun everyDayRunsEachMorningAndJustTodayOnce() {
        val everyDay = farmer().act(Action.SetChore(Chore.WATER_CROPS, everyDay = true)).act(Action.Sleep)
            .act(Action.Sleep)
        assertEquals(GameDate(5), everyDay.date)
        assertEquals(ChoreResult(Chore.WATER_CROPS, done = 3), everyDay.p().morning?.chore)
        assertEquals(Chore.WATER_CROPS, everyDay.p().spouse!!.chore)

        val once = farmer().act(Action.SetChore(Chore.WATER_CROPS, everyDay = false)).act(Action.Sleep)
        assertEquals(ChoreResult(Chore.WATER_CROPS, done = 3), once.p().morning?.chore)
        // Cleared after the morning it ran: the next morning does nothing.
        assertNull(once.p().spouse!!.chore)
        val next = once.act(Action.Sleep)
        assertNull(next.p().morning)
        assertFalse(next.p().plots.filterIsInstance<Plot.Growing>().any { it.wateredToday })
    }

    @Test
    fun askedBeforeSixItRunsAtOnceAndOnlyOnceToday() {
        val early = farmer(clock = Clock.at(5, 30))
        val asked = early.act(Action.SetChore(Chore.WATER_CROPS, everyDay = false))
        // Today's chore: the two dry plots watered now; the watered one isn't watered twice.
        assertEquals(MorningSummary(GameDate(3), ChoreResult(Chore.WATER_CROPS, done = 2)), asked.p().morning)
        assertTrue(asked.p().plots.filterIsInstance<Plot.Growing>().all { it.wateredToday })
        assertEquals(early.p().can - 2 * Balance.DEFAULT.toolWearPerUse, asked.p().can)
        assertEquals(Clock.at(5, 30), asked.p().clock)
        assertNull(asked.p().spouse!!.chore)
        // One chore a day: asking again before 06:00 waits for tomorrow.
        val again = asked.act(Action.SetChore(Chore.WATER_CROPS, everyDay = true))
        assertEquals(asked.p().morning, again.p().morning)
        assertEquals(Chore.WATER_CROPS, again.p().spouse!!.chore)
        assertEquals(asked.p().can, again.p().can)
        val tomorrow = again.act(Action.Sleep)
        assertEquals(ChoreResult(Chore.WATER_CROPS, done = 3), tomorrow.p().morning?.chore)
    }

    @Test
    fun aRainyMorningLeavesNothingToWater() {
        val morning = farmer(rain = true).act(Action.SetChore(Chore.WATER_CROPS, everyDay = true)).act(Action.Sleep)
        assertEquals(Weather.RAIN, morning.weather)
        assertEquals(ChoreResult(Chore.WATER_CROPS, done = 0), morning.p().morning?.chore)
        assertEquals(farmer(rain = true).act(Action.Sleep).p().can, morning.p().can)
    }

    @Test
    fun feedingTakesTheFeedStockAsFarAsItGoes() {
        val t = Balance.DEFAULT.livestock
        // Enough for the two hens, not the pig: the pig is short, the corn stays in the bag.
        val feed = 2 * t.chickenFeedGrams + 10
        val asked = butcher(clock = Clock.at(5, 0), feed = feed).act(Action.SetChore(Chore.FEED_ANIMALS, false))
        val p = asked.p()
        assertEquals(ChoreResult(Chore.FEED_ANIMALS, done = 2, short = 1), p.morning?.chore)
        assertEquals(listOf(true, true, false), p.animals.map { it.fedToday })
        assertEquals(10L, p.feedGrams)
        assertEquals(5L, p.inventory.count(ItemIds.CORN))
        assertEquals(butcher(clock = Clock.at(5, 0), feed = feed).p().skillMilliXp, p.skillMilliXp)
        assertEquals(Clock.at(5, 0), p.clock)
        // The player can feed the pig after (with corn).
        assertNull(asked.refused(Action.FeedAnimals))
    }

    @Test
    fun feedingEveryMorningWithEnoughStock() {
        val t = Balance.DEFAULT.livestock
        val day = 2 * t.chickenFeedGrams + t.pigFeedGrams
        val evening = butcher(feed = 3 * day).act(Action.SetChore(Chore.FEED_ANIMALS, everyDay = true))
            .act(Action.FeedAnimals)
        val morning = evening.act(Action.Sleep)
        assertEquals(ChoreResult(Chore.FEED_ANIMALS, done = 3), morning.p().morning?.chore)
        assertTrue(morning.p().animals.all { it.fedToday })
        assertEquals(evening.p().feedGrams - day, morning.p().feedGrams)
        assertEquals(Rejection.AlreadyFed, morning.refused(Action.FeedAnimals))
    }

    @Test
    fun separationKeepsTheFriendshipAndCostsNothing() {
        val home = farmer().withPlayer {
            it.copy(
                reputation = 12,
                furniture = it.furniture.copy(box = it.furniture.box + (FurnitureKind.PLANT to 1)),
            )
        }.act(Action.SetChore(Chore.WATER_CROPS, everyDay = true))
        val apart = home.act(Action.Separate)
        val p = apart.p()
        assertNull(p.spouse)
        assertEquals(1_000, p.friendshipWith("ivy").points)
        assertFalse(p.friendshipWith("ivy").married)
        assertEquals(home.p().cash, p.cash)
        assertEquals(12, p.reputation)
        assertEquals(1, p.furniture.box[FurnitureKind.PLANT])
        assertEquals(home.p().clock, p.clock)
        // No chore after: the morning does nothing, and asking again is refused.
        assertNull(apart.act(Action.Sleep).p().morning)
        assertEquals(Rejection.NotMarried, apart.refused(Action.SetChore(Chore.WATER_CROPS, everyDay = true)))
    }

    @Test
    fun choresSurviveASave() {
        val asked = farmer(clock = Clock.at(5, 30)).act(Action.SetChore(Chore.WATER_CROPS, everyDay = true))
            .copy(tunables = Balance.DEFAULT.copy(relationships = Balance.DEFAULT.relationships.copy(choreHour = 7)))
        assertNotNull(asked.p().morning)
        assertEquals(DecodeResult.Ok(asked, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(asked)))
    }

    @Test
    fun aVersion33SaveLoadsWithNoChores() {
        assertEquals(36, SaveCodec.CURRENT_VERSION)
        val state = farmer()
        val text = SaveCodec.encode(state).replace("\"version\":${SaveCodec.CURRENT_VERSION}", "\"version\":33")
        val result = assertIs<DecodeResult.Ok>(SaveCodec.decode(text))
        assertEquals(33, result.fromVersion)
        assertEquals(state, result.state)
        assertNull(result.state.p().spouse!!.chore)
        assertNull(result.state.p().morning)
        // A v33 relationships block without choreHour gets the default.
        val old = SaveCodec.encode(state)
            .replace(Regex("\"relationships\":\\{[^}]*\\}"), "\"relationships\":{\"askOutHearts\":8}")
            .replace("\"version\":${SaveCodec.CURRENT_VERSION}", "\"version\":33")
        assertEquals(
            RelationshipTunables(),
            assertIs<DecodeResult.Ok>(SaveCodec.decode(old)).state.tunables.relationships,
        )
    }
}
