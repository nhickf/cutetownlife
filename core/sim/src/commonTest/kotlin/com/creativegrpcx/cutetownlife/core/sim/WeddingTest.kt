package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Calendar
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

/** CTL-902: setting the wedding day, the wedding, a missed day, the notices and moving in. */
class WeddingTest {
    private val t = Balance.DEFAULT.relationships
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

    /** A farmer on [day] (day 3: a Wednesday, nobody's birthday, no festival or payday) at [clock]. */
    private fun farmer(day: Int = 3, clock: Clock = Clock.at(9, 0)) =
        GameState.newFarmer(seed = 1).noStorms().copy(date = GameDate(day)).withPlayer {
            it.copy(clock = clock, cash = 10_000)
        }

    private fun GameState.withItem(itemId: String, n: Long = 1) =
        withPlayer { it.copy(inventory = it.inventory.add(itemId, n, date)) }

    /** Engaged to Ivy with a [ring], the wedding set for [day] at [place] (null: not set), the bands in the bag. */
    private fun GameState.engaged(
        ring: RingTier = RingTier.SIMPLE,
        day: Int? = null,
        place: WeddingPlace = WeddingPlace.PLAZA,
        id: String = "p1",
        villager: String = "ivy",
    ) = withPlayer(id) {
        it.copy(
            partner = Partner(villager, since = GameDate(1)),
            engaged = Engagement(
                villager,
                ring,
                since = GameDate(2),
                day = day?.let(::GameDate),
                place = place.takeIf { day != null },
            ),
            friendship = it.friendship + (villager to Friendship(points = 1_000, met = true)),
            inventory = it.inventory.add(bands, 1, date),
        )
    }

    /** A second player, p2, a copy of p1 with nothing of p1's romance. */
    private fun GameState.withSecondPlayer() = copy(
        players = players + p().copy(id = "p2", partner = null, engaged = null, inventory = Inventory()),
    )

    @Test
    fun theDefaults() {
        assertEquals(7, t.weddingLeadDays)
        assertEquals(10, t.weddingStartHour)
        assertEquals(12, t.weddingEndHour)
        assertEquals(120, t.weddingMinutes)
        assertEquals(10, t.simpleWeddingReputation)
        assertEquals(20, t.fineWeddingReputation)
        assertEquals(12, t.simpleWeddingGuests)
        assertEquals(24, t.fineWeddingGuests)
        assertEquals(115, t.fineWeddingDemandPercent)
        assertEquals(3, t.weddingMissedDays)
        // Nested in relationships: Tunables' constructor keeps its slots.
        assertEquals(4, Tunables.CONSTRUCTOR_SLOTS_LEFT) // CTL-915, CTL-926, CTL-932 and CTL-941 took one each
    }

    @Test
    fun settingTheDay() {
        val state = farmer().engaged()
        val set = state.act(Action.SetWeddingDay(GameDate(11), WeddingPlace.VILLAGE_HALL)).state
        val engaged = assertNotNull(set.p().engaged)
        assertEquals(GameDate(11), engaged.day)
        assertEquals(WeddingPlace.VILLAGE_HALL, engaged.place)
        // No clock, nothing spent, the bands still in the bag.
        assertEquals(state.p().clock, set.p().clock)
        assertEquals(state.p().cash, set.p().cash)
        assertEquals(1, set.p().inventory.count(bands))
        assertEquals(
            listOf(Wedding("p1", "ivy", RingTier.SIMPLE, WeddingPlace.VILLAGE_HALL, GameDate(11))),
            set.weddings(),
        )
        // Setting again moves it, by the same rules.
        val moved = set.act(Action.SetWeddingDay(GameDate(12), WeddingPlace.PLAZA)).state
        assertEquals(GameDate(12), moved.p().engaged?.day)
        assertEquals(WeddingPlace.PLAZA, moved.p().engaged?.place)
        assertEquals(
            Rejection.TooSoon(GameDate(10)),
            moved.refused(Action.SetWeddingDay(GameDate(9), WeddingPlace.PLAZA)),
        )
    }

    @Test
    fun settingTheDayRefusals() {
        val place = WeddingPlace.PLAZA
        // Not engaged (dating only).
        val dating = farmer().withPlayer { it.copy(partner = Partner("ivy", GameDate(1))) }.withItem(bands)
        assertEquals(Rejection.NotEngaged, dating.refused(Action.SetWeddingDay(GameDate(11), place)))
        val state = farmer().engaged()
        // At least 7 days out: day 3 + 7 = day 10 is the earliest.
        assertEquals(Rejection.TooSoon(GameDate(10)), state.refused(Action.SetWeddingDay(GameDate(9), place)))
        assertEquals(Rejection.TooSoon(GameDate(10)), state.refused(Action.SetWeddingDay(GameDate(3), place)))
        // Day 10 is the Summer Fruit Fair.
        assertEquals("Summer Fruit Fair", Calendar.festivalOn(GameDate(10))?.name)
        assertEquals(
            Rejection.FestivalDay("Summer Fruit Fair"),
            state.refused(Action.SetWeddingDay(GameDate(10), place)),
        )
        // Ivy's birthday: Typhoon 24 = day 80.
        assertEquals(Season.TYPHOON to 24, GameDate(80).season to GameDate(80).dayOfSeason)
        assertEquals(Rejection.BirthdayDay("ivy"), state.refused(Action.SetWeddingDay(GameDate(80), place)))
        assertNull(state.refused(Action.SetWeddingDay(GameDate(81), place)))
        // Another player's wedding that day: one a world a day.
        val two = state.withSecondPlayer().engaged(id = "p2", villager = "dante", day = 11)
        assertEquals(Rejection.DayTaken(GameDate(11)), two.refused(Action.SetWeddingDay(GameDate(11), place)))
        assertNull(two.refused(Action.SetWeddingDay(GameDate(12), place)))
        // The bands in the bag.
        val noBands = state.withPlayer { it.copy(inventory = Inventory()) }
        assertEquals(Rejection.NeedBands, noBands.refused(Action.SetWeddingDay(GameDate(11), place)))
    }

    @Test
    fun holdingTheWedding() {
        val state = farmer(day = 11, clock = Clock.at(10, 0)).engaged(day = 11, place = WeddingPlace.VILLAGE_HALL)
        val outcome = state.act(Action.HoldWedding(WeddingPlace.VILLAGE_HALL))
        val after = outcome.state.p()
        assertEquals(Clock.at(12, 0), after.clock)
        assertEquals(state.p().stamina, after.stamina)
        assertEquals(0, after.inventory.count(bands))
        assertEquals(Spouse("ivy", since = GameDate(11), ring = RingTier.SIMPLE), after.spouse)
        assertNull(after.partner)
        assertNull(after.engaged)
        assertEquals(state.p().reputation + 10, after.reputation)
        assertTrue(after.friendshipWith("ivy").married)
        assertEquals(1_000, after.friendshipWith("ivy").points)
        assertEquals(WeddingResult("ivy", RingTier.SIMPLE, guests = 12, reputation = 10), outcome.wedding)
        assertTrue(outcome.state.weddings().isEmpty())
        // Started at 11:59, it still goes through (two hours on the clock).
        val late = farmer(day = 11, clock = Clock.at(11, 59)).engaged(day = 11)
        assertEquals(Clock.at(13, 59), late.act(Action.HoldWedding(WeddingPlace.PLAZA)).state.p().clock)
    }

    @Test
    fun aFineRingsWedding() {
        val state = farmer(day = 11, clock = Clock.at(10, 30)).engaged(ring = RingTier.FINE, day = 11)
        val outcome = state.act(Action.HoldWedding(WeddingPlace.PLAZA))
        assertEquals(WeddingResult("ivy", RingTier.FINE, guests = 24, reputation = 20), outcome.wedding)
        assertEquals(state.p().reputation + 20, outcome.state.p().reputation)
        assertEquals(RingTier.FINE, outcome.state.p().spouse?.ring)
    }

    @Test
    fun holdingTheWeddingRefusals() {
        val place = WeddingPlace.PLAZA
        assertEquals(Rejection.NotEngaged, farmer(day = 11, clock = Clock.at(10, 0)).refused(Action.HoldWedding(place)))
        // Not set, or set for another day.
        val notSet = farmer(day = 11, clock = Clock.at(10, 0)).engaged()
        assertEquals(Rejection.NotWeddingDay(null), notSet.refused(Action.HoldWedding(place)))
        val tomorrow = farmer(day = 11, clock = Clock.at(10, 0)).engaged(day = 12)
        assertEquals(Rejection.NotWeddingDay(GameDate(12)), tomorrow.refused(Action.HoldWedding(place)))
        // At its place.
        val state = farmer(day = 11, clock = Clock.at(10, 0)).engaged(day = 11, place = WeddingPlace.PLAZA)
        assertEquals(
            Rejection.NotHere(WeddingPlace.PLAZA.name),
            state.refused(Action.HoldWedding(WeddingPlace.VILLAGE_HALL)),
        )
        // In its hours: from 10:00 and before 12:00.
        val early = state.withPlayer { it.copy(clock = Clock.at(9, 59)) }
        assertEquals(Rejection.TooEarlyForWedding(Clock.at(10, 0)), early.refused(Action.HoldWedding(place)))
        val late = state.withPlayer { it.copy(clock = Clock.at(12, 0)) }
        assertEquals(Rejection.TooLateForWedding(Clock.at(12, 0)), late.refused(Action.HoldWedding(place)))
        // The bands in the bag.
        val noBands = state.withPlayer { it.copy(inventory = Inventory()) }
        assertEquals(Rejection.NeedBands, noBands.refused(Action.HoldWedding(place)))
    }

    @Test
    fun aFineRingsDayLiftsTheVillagesDemand() {
        // Day 11: Dry 11, no payday, festival or storm.
        val plain = farmer(day = 11, clock = Clock.at(10, 0))
        assertEquals(100, plain.demandMultiplierPercent())
        assertFalse(plain.fineWeddingToday())
        // A simple ring's day doesn't.
        assertEquals(100, plain.engaged(ring = RingTier.SIMPLE, day = 11).demandMultiplierPercent())
        // A fine ring's day does, before the wedding and after it.
        val fine = plain.engaged(ring = RingTier.FINE, day = 11)
        assertTrue(fine.fineWeddingToday())
        assertEquals(115, fine.demandMultiplierPercent())
        val married = fine.act(Action.HoldWedding(WeddingPlace.PLAZA)).state
        assertEquals(115, married.demandMultiplierPercent())
        // Not on another day.
        assertEquals(100, plain.engaged(ring = RingTier.FINE, day = 12).demandMultiplierPercent())
        assertEquals(100, married.copy(date = GameDate(12)).demandMultiplierPercent())
        // Multiplied with a payday's 130 (day 15) and capped as they are.
        val payday = farmer(day = 15, clock = Clock.at(10, 0)).engaged(ring = RingTier.FINE, day = 15)
        assertEquals(
            payday.tunables.combinedMultiplierPercent(listOf(130, 115)),
            payday.demandMultiplierPercent(),
        )
    }

    @Test
    fun aMissedWeddingMovesThreeDaysOnWithANotice() {
        val state = farmer(day = 3).engaged(day = 3)
        val morning = state.act(Action.Sleep).state
        assertEquals(GameDate(4), morning.date)
        val engaged = assertNotNull(morning.p().engaged)
        assertEquals(GameDate(6), engaged.day)
        assertEquals(WeddingPlace.PLAZA, engaged.place)
        // Nothing lost.
        assertEquals(1, morning.p().inventory.count(bands))
        assertEquals("ivy", morning.p().partner?.villagerId)
        val moved = morning.p().inbox.single { it.kind == NoticeKind.WEDDING_MOVED }
        assertEquals(Notice(4, NoticeFrom.VILLAGE_HALL, NoticeKind.WEDDING_MOVED, listOf("ivy", "6")), moved)
    }

    @Test
    fun aMissedWeddingSkipsAFestival() {
        // Missed on day 7: day 10 is the Summer Fruit Fair, so day 11.
        val morning = farmer(day = 7).engaged(day = 7).act(Action.Sleep).state
        assertEquals(GameDate(11), morning.p().engaged?.day)
        assertEquals(
            listOf("ivy", "11"),
            morning.p().inbox.single { it.kind == NoticeKind.WEDDING_MOVED }.args,
        )
    }

    @Test
    fun theEveNotice() {
        // The wedding on day 5: the notice is written on day 3's night and arrives on day 4, the eve.
        val eve = farmer(day = 3).engaged(day = 5, place = WeddingPlace.VILLAGE_HALL).act(Action.Sleep).state
        assertEquals(
            Notice(4, NoticeFrom.VILLAGE_HALL, NoticeKind.WEDDING_TOMORROW, listOf("ivy", "VILLAGE_HALL")),
            eve.p().inbox.single { it.kind == NoticeKind.WEDDING_TOMORROW },
        )
        // Not on other nights.
        val early = farmer(day = 3).engaged(day = 6).act(Action.Sleep).state
        assertTrue(early.p().inbox.none { it.kind == NoticeKind.WEDDING_TOMORROW })
        assertTrue(early.p().inbox.none { it.kind == NoticeKind.WEDDING_MOVED })
    }

    @Test
    fun theSpouseMovesInTheMorningAfter() {
        val state = farmer(day = 11, clock = Clock.at(10, 0)).engaged(day = 11)
        val plants = state.p().furniture.box[FurnitureKind.PLANT] ?: 0
        val married = state.act(Action.HoldWedding(WeddingPlace.PLAZA)).state
        assertFalse(assertNotNull(married.p().spouse).movedIn)
        val morning = married.act(Action.Sleep).state
        assertTrue(assertNotNull(morning.p().spouse).movedIn)
        assertEquals(plants + 1, morning.p().furniture.box[FurnitureKind.PLANT])
        assertTrue(assertNotNull(morning.lastNight).players.single().spouseMovedIn)
        // Once: the next night moves nobody in.
        val next = morning.act(Action.Sleep).state
        assertEquals(plants + 1, next.p().furniture.box[FurnitureKind.PLANT])
        assertFalse(assertNotNull(next.lastNight).players.single().spouseMovedIn)
        // No missed-wedding notice for a wedding held.
        assertTrue(morning.p().inbox.none { it.kind == NoticeKind.WEDDING_MOVED })
    }

    @Test
    fun aMarriedPlayerAsksNobodyOutAndGivesTheSpouseGifts() {
        val married = farmer(day = 11, clock = Clock.at(10, 0)).engaged(day = 11)
            .act(Action.HoldWedding(WeddingPlace.PLAZA)).state
            .withPlayer {
                it.copy(friendship = it.friendship + ("dante" to Friendship(points = 1_000, met = true)))
            }
            .withItem(ItemIds.FRIENDSHIP_BRACELET, 2)
        // Jewelry to another candidate at 10 hearts: a kind no, nothing taken.
        assertEquals(
            Rejection.DatingSomeoneElse("dante", playerDates = "ivy"),
            married.refused(Action.GiveGift("dante", ItemIds.FRIENDSHIP_BRACELET)),
        )
        // Jewelry to the spouse is a gift.
        val gift = assertNotNull(married.act(Action.GiveGift("ivy", ItemIds.FRIENDSHIP_BRACELET)).gift)
        assertFalse(gift.askedOut)
        assertFalse(gift.proposed)
        // Another player can't ask the spouse out.
        val other = married.withSecondPlayer().withPlayer("p2") {
            it.copy(
                spouse = null,
                friendship = mapOf("ivy" to Friendship(points = 1_000, met = true)),
                inventory = Inventory().add(ItemIds.FRIENDSHIP_BRACELET, 1, GameDate(11)),
            )
        }
        assertEquals(
            Rejection.DatingSomeoneElse("ivy", playerDates = null),
            other.refused(Action.GiveGift("ivy", ItemIds.FRIENDSHIP_BRACELET), id = "p2"),
        )
    }

    @Test
    fun theWeddingSurvivesASave() {
        val set = farmer().engaged(ring = RingTier.FINE).act(Action.SetWeddingDay(GameDate(11), WeddingPlace.PLAZA))
            .state
        assertEquals(DecodeResult.Ok(set, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(set)))
        val married = farmer(day = 11, clock = Clock.at(10, 0)).engaged(day = 11)
            .act(Action.HoldWedding(WeddingPlace.PLAZA)).state
            .act(Action.Sleep).state
            .copy(tunables = Balance.DEFAULT.copy(relationships = t.copy(weddingLeadDays = 9)))
        assertEquals(DecodeResult.Ok(married, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(married)))
    }

    @Test
    fun aVersion32SaveLoadsWithNobodyMarried() {
        assertEquals(46, SaveCodec.CURRENT_VERSION)
        val state = farmer().engaged()
        val text = SaveCodec.encode(state).replace("\"version\":${SaveCodec.CURRENT_VERSION}", "\"version\":32")
        val result = assertIs<DecodeResult.Ok>(SaveCodec.decode(text))
        assertEquals(32, result.fromVersion)
        assertNull(result.state.p().spouse)
        assertNull(result.state.p().engaged?.day)
        assertEquals(state, result.state)
        // A v32 relationships block without the wedding numbers gets the defaults.
        val old = SaveCodec.encode(state)
            .replace(Regex("\"relationships\":\\{[^}]*\\}"), "\"relationships\":{\"askOutHearts\":8}")
            .replace("\"version\":${SaveCodec.CURRENT_VERSION}", "\"version\":32")
        assertEquals(
            RelationshipTunables(),
            assertIs<DecodeResult.Ok>(SaveCodec.decode(old)).state.tunables.relationships,
        )
    }
}
