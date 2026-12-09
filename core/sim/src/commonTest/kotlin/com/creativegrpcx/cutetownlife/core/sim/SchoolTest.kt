package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Pronoun
import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.model.Weekday
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/**
 * CTL-918: school days and hours, the subjects, the season's fee, the [Rejection.AtSchool] refusals, [Action.Teach]
 * and its refusals, the teen's chore with and without the spouse's, and the save.
 */
class SchoolTest {
    private fun GameState.p(): Player = players.first { it.id == "p1" }

    private fun GameState.withPlayer(change: (Player) -> Player) =
        copy(players = players.map { if (it.id == "p1") change(it) else it })

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, PlayerAction("p1", action))
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.refused(action: Action): Rejection? = reduce(this, PlayerAction("p1", action)).rejection

    private fun GameState.calm() = copy(
        forecast = emptyList(),
        tunables = tunables.copy(
            stormTenthsPerSeason = emptyMap(),
            rainChancePercent = Season.entries.associateWith { 0 },
        ),
    )

    private fun Player.married() = copy(
        spouse = Spouse("ivy", since = GameDate(1), ring = RingTier.SIMPLE, movedIn = true),
        friendship = friendship + ("ivy" to Friendship(points = 1_000, met = true, married = true)),
    )

    /** A child of [age] years on day 1 (arrived then): 0 a baby, 1 a child, 2 a teen, 3 a young adult. */
    private fun kid(n: Int, age: Int, name: String = "Luz") =
        Child("child-$n", name, Pronoun.SHE, GameDate(1), adopted = age > 0, ageAtArrival = age)

    private val baby = kid(1, 0, "Tala")
    private val pupil = kid(2, 1, "Luz")
    private val teen = kid(3, 2, "Nico")
    private val grown = kid(4, 3, "Ana")

    /** A married farmer on [day] at [clock] with [children]; Farming and Cooking started, Fishing not. */
    private fun home(day: Int = 1, clock: Clock = Clock.at(16, 0), vararg children: Child) =
        GameState.newFarmer(seed = 1).calm().copy(date = GameDate(day)).withPlayer {
            it.married().copy(
                clock = clock,
                family = Family(children.toList()),
                skillMilliXp = mapOf(Skill.FARMING to 120_000L, Skill.COOKING to 5_000L),
            )
        }

    private fun GameState.kid(id: String): Child = p().family.children.first { it.id == id }

    @Test
    fun theSchoolNumbers() {
        val family = Balance.DEFAULT.family
        assertEquals(300L, family.schoolFeePesos)
        assertEquals(8, family.schoolStartHour)
        assertEquals(15, family.schoolEndHour)
        assertEquals(10, family.schoolXp)
        assertEquals(15, family.teachXp)
        assertEquals(15, family.teachMinutes)
        assertEquals(Clock.at(15, 0), family.schoolEnds)
        assertEquals(4, Tunables.CONSTRUCTOR_SLOTS_LEFT) // CTL-926, CTL-932 and CTL-941 took one each
    }

    @Test
    fun schoolIsMondayToFridayAndNeverOnAFestival() {
        // Every season starts on a Monday: Dry 1..5 are Monday..Friday, 6 and 7 the weekend.
        (1..5).forEach { assertTrue(isSchoolDay(GameDate(it)), "Dry $it") }
        assertFalse(isSchoolDay(GameDate(6)))
        assertFalse(isSchoolDay(GameDate(7)))
        // Dry 10, the Summer Fruit Fair, is a Wednesday.
        assertEquals(Weekday.WEDNESDAY, GameDate(10).weekday)
        assertFalse(isSchoolDay(GameDate(10)))
        assertTrue(isSchoolDay(GameDate(9)))
        // Rainy 3, the Planting Festival (a Wednesday), too.
        assertFalse(isSchoolDay(GameDate(28 + 3)))
    }

    @Test
    fun aPupilIsAtSchoolFromEightUpToThree() {
        val t = Balance.DEFAULT.family
        val monday = GameDate(1)
        assertFalse(pupil.atSchool(monday, Clock.at(7, 59), t))
        assertTrue(pupil.atSchool(monday, Clock.at(8, 0), t))
        assertTrue(pupil.atSchool(monday, Clock.at(14, 59), t))
        assertFalse(pupil.atSchool(monday, Clock.at(15, 0), t))
        assertTrue(teen.atSchool(monday, Clock.at(10, 0), t))
        // Babies and young adults don't go; nobody goes on a weekend or a festival.
        assertFalse(baby.atSchool(monday, Clock.at(10, 0), t))
        assertFalse(grown.atSchool(monday, Clock.at(10, 0), t))
        assertFalse(pupil.atSchool(GameDate(6), Clock.at(10, 0), t))
        assertFalse(pupil.atSchool(GameDate(10), Clock.at(10, 0), t))
    }

    @Test
    fun theSubjectsByWeekdayAndFridaysOwnStream() {
        val state = home()
        assertEquals(Skill.FARMING, state.schoolSubject(GameDate(1), "p1"))
        assertEquals(Skill.FISHING, state.schoolSubject(GameDate(2), "p1"))
        assertEquals(Skill.BUSINESS, state.schoolSubject(GameDate(3), "p1"))
        assertEquals(Skill.COOKING, state.schoolSubject(GameDate(4), "p1"))
        assertNull(state.schoolSubject(GameDate(6), "p1"))
        assertNull(state.schoolSubject(GameDate(10), "p1"))
        // Fridays: one of the four, the same each time asked, and the game's shared stream untouched.
        val fridays = (0 until 40).map { GameDate(5 + 7 * it) }.filter { isSchoolDay(it) }
        val subjects = fridays.map { state.schoolSubject(it, "p1")!! }
        assertTrue(subjects.all { it in SCHOOL_SUBJECTS })
        assertTrue(subjects.toSet().size > 1, "$subjects")
        assertEquals(subjects, fridays.map { state.schoolSubject(it, "p1") })
        assertEquals(state.rngState, home().rngState)
    }

    @Test
    fun theNightAfterASchoolDayGivesEachPupilTenXpInTheSubject() {
        val monday = home(1, Clock.at(16, 0), baby, pupil, teen, grown).act(Action.Sleep)
        assertEquals(mapOf(Skill.FARMING to 10), monday.kid("child-2").skills)
        assertEquals(mapOf(Skill.FARMING to 10), monday.kid("child-3").skills)
        assertEquals(emptyMap(), monday.kid("child-1").skills)
        assertEquals(emptyMap(), monday.kid("child-4").skills)
        // Tuesday adds Fishing.
        val tuesday = monday.copy(players = monday.players.map { it.copy(clock = Clock.at(16, 0)) }).act(Action.Sleep)
        assertEquals(mapOf(Skill.FARMING to 10, Skill.FISHING to 10), tuesday.kid("child-2").skills)
        // No school on a Saturday or a festival: no XP.
        assertEquals(emptyMap(), home(6, Clock.at(16, 0), pupil).act(Action.Sleep).kid("child-2").skills)
        assertEquals(emptyMap(), home(10, Clock.at(16, 0), pupil).act(Action.Sleep).kid("child-2").skills)
        assertEquals(1, pupil.copy(skills = mapOf(Skill.FARMING to 99)).level(Skill.FARMING))
        assertEquals(2, pupil.copy(skills = mapOf(Skill.FARMING to 100)).level(Skill.FARMING))
    }

    @Test
    fun theFeeIsChargedOnASeasonsFirstNightForEachPupil() {
        val with = home(1, Clock.at(16, 0), baby, pupil, teen, grown)
        val fee = with.inflated(300) * 2
        assertEquals(fee, with.schoolFee(with.p()))
        val night = with.act(Action.Sleep)
        val twin = home(1, Clock.at(16, 0)).act(Action.Sleep)
        assertEquals(-fee, night.lastNight!!.players.single { it.playerId == "p1" }.flows[MoneyFlow.SCHOOL_FEE])
        assertEquals(twin.p().cash - fee, night.p().cash)
        assertEquals(FlowClass.SINK, MoneyFlow.SCHOOL_FEE.flowClass)
        // Not on the season's other nights.
        val day2 = home(2, Clock.at(16, 0), pupil).act(Action.Sleep)
        assertNull(day2.lastNight!!.players.single { it.playerId == "p1" }.flows[MoneyFlow.SCHOOL_FEE])
    }

    @Test
    fun whatCashCantCoverOfTheFeeBecomesDebt() {
        val broke = home(1, Clock.at(16, 0), pupil, teen).withPlayer { it.copy(cash = 0) }
        val twin = home(1, Clock.at(16, 0)).withPlayer { it.copy(cash = 0) }
        val night = broke.act(Action.Sleep)
        assertEquals(0L, night.p().cash)
        assertEquals(twin.act(Action.Sleep).p().debt + broke.inflated(300) * 2, night.p().debt)
    }

    @Test
    fun atSchoolTheyCantBeTalkedToGivenGiftsOrTaught() {
        val morning = home(1, Clock.at(10, 0), pupil, teen)
            .withPlayer { it.copy(inventory = it.inventory.add(ItemIds.TOMATO, 2, GameDate(1))) }
        val atSchool = Rejection.AtSchool("child-2", Clock.at(15, 0))
        assertEquals(atSchool, morning.refused(Action.Talk("child-2")))
        assertEquals(atSchool, morning.refused(Action.GiveGift("child-2", ItemIds.TOMATO)))
        assertEquals(atSchool, morning.refused(Action.Teach("child-2", Skill.FARMING)))
        assertEquals(Rejection.AtSchool("child-3", Clock.at(15, 0)), morning.refused(Action.Talk("child-3")))
        // From 15:00, and on a Saturday, they are home.
        val after = morning.withPlayer { it.copy(clock = Clock.at(15, 0)) }
        after.act(Action.Talk("child-2"))
        after.act(Action.GiveGift("child-2", ItemIds.TOMATO))
        home(6, Clock.at(10, 0), pupil).act(Action.Talk("child-2"))
    }

    @Test
    fun teachingTakesFifteenMinutesGivesFifteenXpAndCountsAsTheDaysTalk() {
        val before = home(6, Clock.at(9, 0), pupil)
        val taught = before.act(Action.Teach("child-2", Skill.FARMING))
        assertEquals(Clock.at(9, 15), taught.p().clock)
        assertEquals(before.p().stamina, taught.p().stamina)
        assertEquals(mapOf(Skill.FARMING to 15), taught.kid("child-2").skills)
        assertEquals(6, taught.kid("child-2").taughtOn)
        val friendship = taught.p().friendshipWith("child-2")
        assertEquals(20, friendship.points)
        assertEquals(6, friendship.talkedOn)
        assertTrue(friendship.met)
        // The day's talk is given: talking after gives nothing more.
        assertEquals(20, taught.act(Action.Talk("child-2")).p().friendshipWith("child-2").points)
        // Talked first: teaching still teaches, with no more points.
        val talkedFirst = before.act(Action.Talk("child-2")).act(Action.Teach("child-2", Skill.COOKING))
        assertEquals(20, talkedFirst.p().friendshipWith("child-2").points)
        assertEquals(mapOf(Skill.COOKING to 15), talkedFirst.kid("child-2").skills)
        // A teen is taught too; the player's own XP is untouched.
        val teenTaught = home(6, Clock.at(9, 0), teen).act(Action.Teach("child-3", Skill.FARMING))
        assertEquals(15, teenTaught.kid("child-3").xp(Skill.FARMING))
        assertEquals(before.p().skillMilliXp, teenTaught.p().skillMilliXp)
    }

    @Test
    fun teachingIsRefusedInOrder() {
        val state = home(6, Clock.at(9, 0), baby, pupil, grown)
        assertEquals(Rejection.NoSuchChild("child-9"), state.refused(Action.Teach("child-9", Skill.FARMING)))
        assertEquals(Rejection.NotSchoolAge("child-1"), state.refused(Action.Teach("child-1", Skill.FARMING)))
        assertEquals(Rejection.NotSchoolAge("child-4"), state.refused(Action.Teach("child-4", Skill.FARMING)))
        // Nothing to teach in a skill the player hasn't started.
        assertEquals(Rejection.NothingToTeach(Skill.FISHING), state.refused(Action.Teach("child-2", Skill.FISHING)))
        val taught = state.act(Action.Teach("child-2", Skill.FARMING))
        assertEquals(Rejection.TaughtToday("child-2"), taught.refused(Action.Teach("child-2", Skill.COOKING)))
        // The next day, again.
        assertNull(taught.copy(date = GameDate(7)).teachRefusal(taught.p(), "child-2", Skill.COOKING))
        // Too late: 15 minutes past 02:00.
        val late = state.withPlayer { it.copy(clock = Clock(Clock.DAY_LENGTH - 10)) }
        assertEquals(Rejection.TooLate(Clock.DAY_LENGTH + 5), late.refused(Action.Teach("child-2", Skill.FARMING)))
        // Refused leaves the child as they were.
        assertEquals(emptyMap(), state.kid("child-2").skills)
    }

    private fun growing(watered: Boolean = false) = Plot.Growing(
        ItemIds.TOMATO,
        daysGrown = 0,
        wateredToday = watered,
        daysNeeded = 100,
        yieldUnits = 10,
        regrowsLeft = 0,
    )

    /** A farmer on Saturday Dry 6 at [clock] with three growing plots and an empty one; married when [married]. */
    private fun teenFarm(clock: Clock = Clock.at(9, 0), married: Boolean = true, vararg children: Child) =
        home(6, clock, *children).withPlayer {
            val p = it.copy(plots = listOf(growing(), growing(), growing(), Plot.Empty))
            if (married) p else p.copy(spouse = null)
        }

    @Test
    fun theTeensChoreIsRefusedInOrder() {
        val state = teenFarm(children = arrayOf(pupil, teen))
        fun ask(id: String, chore: Chore = Chore.WATER_CROPS) = Action.SetChore(chore, everyDay = true, childId = id)
        assertEquals(Rejection.NoSuchChild("child-9"), state.refused(ask("child-9")))
        assertEquals(Rejection.NotATeen("child-2"), state.refused(ask("child-2")))
        assertEquals(Rejection.NoAnimals, state.refused(ask("child-3", Chore.FEED_ANIMALS)))
        val bare = state.withPlayer { it.copy(plots = listOf(Plot.Empty)) }
        assertEquals(Rejection.NoCropsToWater, bare.refused(ask("child-3")))
        // A teen needs no spouse.
        val single = teenFarm(married = false, children = arrayOf(teen))
        assertEquals(Chore.WATER_CROPS, single.act(ask("child-3")).kid("child-3").chore)
        assertNull(single.p().spouse)
    }

    @Test
    fun aTeenAloneWatersHalfThePlotsRoundedUp() {
        val asked = teenFarm(married = false, children = arrayOf(teen))
            .act(Action.SetChore(Chore.WATER_CROPS, everyDay = true, childId = "child-3"))
        assertEquals(Clock.at(9, 0), asked.p().clock)
        val morning = asked.act(Action.Sleep)
        assertEquals(2, morning.p().plots.count { it is Plot.Growing && it.wateredToday })
        val result = ChoreResult(Chore.WATER_CROPS, done = 2, childId = "child-3")
        assertEquals(MorningSummary(GameDate(7), teenChores = listOf(result)), morning.p().morning)
        assertEquals(listOf(result), morning.p().morning!!.chores)
        assertFalse(result.bySpouse)
        assertEquals(GameDate(7), morning.kid("child-3").choreDoneOn)
        // Every day: it stays asked.
        assertEquals(Chore.WATER_CROPS, morning.kid("child-3").chore)
    }

    @Test
    fun withTheSpousesSameChoreTheTeenFindsNothingLeft() {
        val asked = teenFarm(children = arrayOf(teen))
            .act(Action.SetChore(Chore.WATER_CROPS, everyDay = true))
            .act(Action.SetChore(Chore.WATER_CROPS, everyDay = false, childId = "child-3"))
        val morning = asked.act(Action.Sleep).p().morning!!
        assertEquals(ChoreResult(Chore.WATER_CROPS, done = 3), morning.chore)
        assertEquals(listOf(ChoreResult(Chore.WATER_CROPS, done = 0, childId = "child-3")), morning.teenChores)
        assertTrue(morning.chores.first().bySpouse)
        // Just today: the teen's chore clears.
        assertNull(asked.act(Action.Sleep).kid("child-3").chore)
    }

    @Test
    fun theSpouseFeedsAndTheTeenWaters() {
        val asked = teenFarm(children = arrayOf(teen)).withPlayer {
            it.copy(animals = listOf(Animal(id = 1, kind = AnimalKind.CHICKEN)), feedGrams = 10_000)
        }
            .act(Action.SetChore(Chore.FEED_ANIMALS, everyDay = true))
            .act(Action.SetChore(Chore.WATER_CROPS, everyDay = true, childId = "child-3"))
        val morning = asked.act(Action.Sleep).p()
        assertEquals(ChoreResult(Chore.FEED_ANIMALS, done = 1), morning.morning!!.chore)
        assertEquals(listOf(ChoreResult(Chore.WATER_CROPS, 2, childId = "child-3")), morning.morning!!.teenChores)
        assertTrue(morning.animals.all { it.fedToday })
    }

    @Test
    fun aTeenFeedsHalfTheHungryAnimals() {
        val herd = (1..3).map { Animal(id = it, kind = AnimalKind.CHICKEN) }
        val asked = teenFarm(married = false, children = arrayOf(teen))
            .withPlayer { it.copy(animals = herd, feedGrams = 10_000) }
            .act(Action.SetChore(Chore.FEED_ANIMALS, everyDay = true, childId = "child-3"))
        val morning = asked.act(Action.Sleep).p()
        assertEquals(2, morning.animals.count { it.fedToday })
        assertEquals(listOf(ChoreResult(Chore.FEED_ANIMALS, 2, childId = "child-3")), morning.morning!!.teenChores)
        // With too little feed, the teen's share comes up short.
        val hungry = teenFarm(married = false, children = arrayOf(teen))
            .withPlayer { it.copy(animals = herd, feedGrams = 0) }
            .act(Action.SetChore(Chore.FEED_ANIMALS, everyDay = true, childId = "child-3"))
            .act(Action.Sleep).p()
        assertEquals(
            listOf(ChoreResult(Chore.FEED_ANIMALS, 0, short = 2, childId = "child-3")),
            hungry.morning!!.teenChores,
        )
    }

    @Test
    fun askedBeforeSixTheTeensChoreRunsAtOnce() {
        val early = teenFarm(clock = Clock.at(5, 30), married = false, children = arrayOf(teen))
            .act(Action.SetChore(Chore.WATER_CROPS, everyDay = true, childId = "child-3"))
        assertEquals(2, early.p().plots.count { it is Plot.Growing && it.wateredToday })
        assertEquals(GameDate(6), early.kid("child-3").choreDoneOn)
        assertEquals(listOf(ChoreResult(Chore.WATER_CROPS, 2, childId = "child-3")), early.p().morning!!.teenChores)
        // Once a day: asking again doesn't run it twice.
        val again = early.act(Action.SetChore(Chore.WATER_CROPS, everyDay = true, childId = "child-3"))
        assertEquals(2, again.p().plots.count { it is Plot.Growing && it.wateredToday })
    }

    @Test
    fun aYoungAdultsChoreNoLongerRuns() {
        val asked =
            teenFarm(married = false, children = arrayOf(grown.copy(chore = Chore.WATER_CROPS, choreEveryDay = true)))
        val morning = asked.act(Action.Sleep).p()
        assertNull(morning.morning)
        assertEquals(0, morning.plots.count { it is Plot.Growing && it.wateredToday })
    }

    @Test
    fun aSavedWorldKeepsSchoolAndAnOlderOneStartsWithout() {
        val played = teenFarm(children = arrayOf(pupil, teen))
            .act(Action.Teach("child-2", Skill.FARMING))
            .act(Action.SetChore(Chore.WATER_CROPS, everyDay = true, childId = "child-3"))
        assertEquals(DecodeResult.Ok(played, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(played)))
        assertEquals(46, SaveCodec.CURRENT_VERSION)
        // A version 36 save: children without school fields, family tunables without the school's numbers.
        val root = Json.parseToJsonElement(SaveCodec.encode(home(6, Clock.at(9, 0), pupil))).jsonObject
        val state = root.getValue("state").jsonObject
        val schoolKeys =
            setOf("schoolFeePesos", "schoolStartHour", "schoolEndHour", "schoolXp", "teachXp", "teachMinutes")
        val tunables = state.getValue("tunables").jsonObject
        val family = tunables["family"]?.jsonObject?.let { JsonObject(it - schoolKeys) }
        val oldTunables = if (family == null) tunables else JsonObject(tunables + ("family" to family))
        val players = JsonArray(
            state.getValue("players").jsonArray.map { player ->
                val p = player.jsonObject
                val fam = p["family"]?.jsonObject ?: return@map p
                val kids = JsonArray(
                    fam.getValue("children").jsonArray.map {
                        JsonObject(it.jsonObject - setOf("skills", "taughtOn", "chore", "choreEveryDay", "choreDoneOn"))
                    },
                )
                JsonObject(p + ("family" to JsonObject(fam + ("children" to kids))))
            },
        )
        val v36 = JsonObject(
            root + ("version" to JsonPrimitive(36)) +
                ("state" to JsonObject(state + ("tunables" to oldTunables) + ("players" to players))),
        )
        val loaded = (SaveCodec.decode(v36.toString()) as DecodeResult.Ok).state
        assertEquals(36, (SaveCodec.decode(v36.toString()) as DecodeResult.Ok).fromVersion)
        assertEquals(pupil, loaded.kid("child-2"))
        assertEquals(Balance.DEFAULT.family, loaded.tunables.family)
    }
}
