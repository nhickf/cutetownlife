package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Pronoun
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Child
import com.creativegrpcx.cutetownlife.core.sim.Chore
import com.creativegrpcx.cutetownlife.core.sim.ChoreResult
import com.creativegrpcx.cutetownlife.core.sim.Family
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Placement
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Plot
import com.creativegrpcx.cutetownlife.core.sim.RingTier
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.Spouse
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.inflated
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.ui.pesos
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/**
 * School and teaching on screen (CTL-919, D-1304): Teach in the child's talk box and its sheet, the teen's Chore, a
 * child away at school, the People profile's school rows, the teen's morning line and the season's school fee.
 * Day 40 is a Friday, a school day.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SchoolViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    private class Recording(private val fake: FakeGameRepository) : GameRepository by fake {
        val sent = mutableListOf<Action>()

        override suspend fun act(action: Action): Outcome? {
            if (action !is Action.ClaimDailyGoal) sent += action
            return fake.act(action)
        }
    }

    private val fake = FakeGameRepository()
    private val game = Recording(fake)

    @BeforeTest
    fun openTheSlot() = runTest { fake.open(1) }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val player get() = fake.game.value!!.player
    private val engine get() = fake.game.value!!.state

    private fun human(change: (Player) -> Player) {
        fake.update { s -> s.copy(players = s.players.map { if (it.human) change(it) else it }) }
    }

    private fun setUp(vararg kids: Child, day: Int = 40) {
        fake.update { it.copy(date = GameDate(day)) }
        human {
            it.copy(
                spouse = Spouse("ivy", engine.date, RingTier.SIMPLE, movedIn = true),
                strayAnswered = true,
                family = Family(kids.toList()),
                furniture = it.furniture.copy(
                    placed = it.furniture.placed + Placement(FurnitureKind.CHILD_BED, 1, 3),
                ),
            )
        }
    }

    private fun kid(number: Int = 1, name: String = "Mara", ageAtArrival: Int = 1) =
        Child("child-$number", name, Pronoun.SHE, GameDate(35), true, ageAtArrival)

    private fun baby() = Child("child-1", "Bibi", Pronoun.SHE, GameDate(38), false, 0)

    private fun teen(name: String = "Luz") = kid(1, name, ageAtArrival = 2)

    private fun started(vararg skills: Skill) = human {
        it.copy(skillMilliXp = it.skillMilliXp + skills.associateWith { 100_000L })
    }

    private fun planted() = human {
        it.copy(
            plots = it.plots.mapIndexed { index, plot ->
                if (index == 0) Plot.Growing(ItemIds.TOMATO, 1, false, 10, 20, 0) else plot
            },
        )
    }

    private suspend fun at(clock: Clock) {
        fake.act(Action.Wait(clock.minutes - player.clock.minutes))
        game.sent.clear()
    }

    private suspend fun TestScope.home(clock: Clock = Clock.at(16, 0)): WorldViewModel {
        at(clock)
        val world = world()
        world.onAction(WorldAction.Moved(HOUSE_DOOR))
        return world
    }

    private suspend fun TestScope.talking(): WorldViewModel {
        val world = home()
        val tile = world.ui.homeChildren.single().tile
        world.onAction(WorldAction.Moved(Tile(tile.x + 1, tile.y)))
        assertEquals(Verb.Talk, world.ui.inReach?.verb)
        world.onAction(WorldAction.Use)
        game.sent.clear()
        return world
    }

    // Teach.

    @Test
    fun teachShowsForAChildAndATeenButNotABaby() = runTest {
        setUp(kid())
        assertEquals("Teach", talking().ui.talk?.teach)

        setUp(teen())
        assertEquals("Teach", talking().ui.talk?.teach)

        setUp(baby())
        val world = home()
        assertNull(engine.childTalkUi(player, "child-1", null)?.teach)
    }

    @Test
    fun theSheetListsOnlyTheSkillsYouStartedWithTheChildsBarAndTheCost() = runTest {
        setUp(kid().copy(skills = mapOf(Skill.FARMING to 120)))
        started(Skill.FARMING, Skill.FISHING)
        val world = talking()
        world.onAction(WorldAction.OpenTeach)

        val sheet = assertNotNull(world.ui.teachSheet)
        assertEquals("Teach Mara", sheet.title)
        assertEquals(listOf(Skill.FARMING, Skill.FISHING), sheet.rows.map { it.skill })
        val farming = sheet.rows.first()
        assertEquals("Farming", farming.name)
        assertEquals("Lv 2", farming.level)
        assertEquals("+15 XP · 15 min", farming.cost)
        assertTrue(farming.fraction > 0f && farming.fraction < 1f)
        assertTrue(farming.progress.startsWith("120 / "), farming.progress)
        assertNull(farming.blocked)
        assertNull(sheet.empty)
    }

    @Test
    fun withNothingStartedTheSheetSaysSo() = runTest {
        setUp(kid())
        human { it.copy(skillMilliXp = emptyMap()) }
        val world = talking()
        world.onAction(WorldAction.OpenTeach)
        val sheet = assertNotNull(world.ui.teachSheet)
        assertTrue(sheet.rows.isEmpty())
        assertEquals("Nothing to teach yet.", sheet.empty)
    }

    @Test
    fun teachingSendsTeachClosesTheSheetAndToasts() = runTest {
        setUp(kid())
        started(Skill.FARMING)
        val world = talking()
        world.onAction(WorldAction.OpenTeach)
        world.onAction(WorldAction.TeachSkill(Skill.FARMING))

        assertEquals(listOf<Action>(Action.Teach("child-1", Skill.FARMING)), game.sent.toList())
        assertNull(world.ui.teachSheet)
        assertNotNull(world.ui.talk, "the talk box again")
        assertEquals("Taught Mara Farming · +15 XP", world.ui.toast?.message)
        assertEquals(15, player.family.children.single().skills[Skill.FARMING])
    }

    @Test
    fun aSecondLessonTheSameDayIsDisabledTaughtToday() = runTest {
        setUp(kid())
        started(Skill.FARMING)
        val world = talking()
        world.onAction(WorldAction.OpenTeach)
        world.onAction(WorldAction.TeachSkill(Skill.FARMING))
        world.onAction(WorldAction.OpenTeach)

        assertEquals("Taught today", world.ui.teachSheet?.rows?.single()?.blocked)
        game.sent.clear()
        world.onAction(WorldAction.TeachSkill(Skill.FARMING))
        assertTrue(game.sent.isEmpty())
        assertEquals("Taught today", world.ui.toast?.message)
    }

    @Test
    fun atSchoolAndTooLateAreDisabledWithWhy() = runTest {
        setUp(kid())
        started(Skill.FARMING)
        at(Clock.at(10, 0))
        assertEquals(
            "At school until 15:00",
            engine.teachSheet(player, "child-1")?.rows?.single()?.blocked,
        )
        at(Clock(Clock.DAY_LENGTH - 10))
        assertEquals("Too late", engine.teachSheet(player, "child-1")?.rows?.single()?.blocked)
    }

    @Test
    fun backClosesTheTeachSheetFirst() = runTest {
        setUp(kid())
        val world = talking()
        world.onAction(WorldAction.OpenTeach)
        world.onAction(WorldAction.Back)
        assertNull(world.ui.teachSheet)
        assertNotNull(world.ui.talk)
    }

    // The teen's chore.

    @Test
    fun choreShowsOnlyForATeenAndAsksTheTeen() = runTest {
        setUp(kid())
        assertNull(talking().ui.talk?.chore)

        setUp(teen())
        planted()
        val world = talking()
        assertEquals("Chore", world.ui.talk?.chore)
        world.onAction(WorldAction.OpenChore)
        val sheet = assertNotNull(world.ui.choreSheet)
        assertEquals("A chore for Luz", sheet.title)
        assertEquals(CHORE_TOMORROW, sheet.runs, "16:00 is past 06:00")
        assertNull(sheet.options.first { it.chore == Chore.WATER_CROPS }.blocked)
        assertEquals("No animals", sheet.options.first { it.chore == Chore.FEED_ANIMALS }.blocked)

        world.onAction(WorldAction.ChooseChoreEveryDay(true))
        world.onAction(WorldAction.AskChore)
        assertEquals(
            listOf<Action>(Action.SetChore(Chore.WATER_CROPS, everyDay = true, childId = "child-1")),
            game.sent.toList(),
        )
        assertNull(world.ui.choreSheet)
        assertEquals(TEEN_CHORE_ASKED, world.ui.talk?.line)
        assertEquals(Chore.WATER_CROPS, player.family.children.single().chore)
    }

    @Test
    fun aTeensChoreWithNoCropsIsRefused() = runTest {
        setUp(teen())
        val world = talking()
        world.onAction(WorldAction.OpenChore)
        assertEquals("No crops planted", world.ui.choreSheet?.blocked)
        world.onAction(WorldAction.AskChore)
        assertTrue(game.sent.isEmpty())
        assertEquals("No crops planted", world.ui.toast?.message)
    }

    // At school.

    @Test
    fun aChildIsNotAtHomeDuringSchoolButIsAfterAndOnSaturday() = runTest {
        setUp(kid())
        val world = home(Clock.at(10, 0))
        assertTrue(world.ui.homeChildren.isEmpty(), "at school on a Friday at 10:00")

        at(Clock.at(16, 0))
        world.onAction(WorldAction.Moved(Tile(5, 3)))
        assertEquals(1, world.ui.homeChildren.size, "home from school at 16:00")
    }

    @Test
    fun aChildStaysHomeOnSaturday() = runTest {
        setUp(kid(), day = 41)
        val world = home(Clock.at(10, 0))
        assertEquals(1, world.ui.homeChildren.size)
    }

    // The profile.

    @Test
    fun theProfileShowsSchoolSkillsTheFeeTheChoreAndTheFuture() = runTest {
        setUp(teen().copy(skills = mapOf(Skill.FARMING to 120, Skill.LABOR to 5), chore = Chore.FEED_ANIMALS))
        val profile = assertNotNull(engine.childProfile(player, "child-1")?.school)

        assertEquals(
            listOf("Farming", "Fishing", "Business", "Cooking", "Labor"),
            profile.rows.map { it.name },
        )
        assertEquals("Lv 2", profile.rows.first().level)
        assertTrue(profile.rows.first().fraction > 0f)
        assertEquals("School fee ${pesos(engine.inflated(300))} a season", profile.fee)
        assertEquals("Chore: Feed the animals · just today", profile.chore)
        assertEquals("At young adult: helper or her own life", profile.future)
    }

    @Test
    fun aChildHasNoChoreLineAndATeenWithNoneSaysSo() = runTest {
        setUp(kid())
        assertNull(engine.childProfile(player, "child-1")?.school?.chore)
        setUp(teen())
        assertEquals("No chore asked", engine.childProfile(player, "child-1")?.school?.chore)
    }

    @Test
    fun aBabyHasNoSchoolLinesAndAYoungAdultOnlySkills() = runTest {
        setUp(baby())
        assertNull(engine.childProfile(player, "child-1")?.school)

        setUp(kid(ageAtArrival = 3).copy(skills = mapOf(Skill.COOKING to 40)))
        val school = assertNotNull(engine.childProfile(player, "child-1")?.school)
        assertEquals(listOf("Cooking"), school.rows.map { it.name })
        assertNull(school.fee)
        // CTL-972: a young adult's profile says their future (not chosen yet here).
        assertEquals("Not chosen yet: helper or her own life", school.future)
    }

    // The morning.

    @Test
    fun theMorningCardNamesWhatTheTeenDid() = runTest {
        setUp(teen().copy(chore = Chore.WATER_CROPS, choreEveryDay = true))
        planted()
        val world = world()
        game.act(Action.Sleep)

        val result = assertNotNull(player.morning?.teenChores?.single(), "the chore ran at 06:00")
        assertEquals("child-1", result.childId)
        assertEquals(teenChoreMorningLine("Luz", result), world.ui.morning?.today?.first())
    }

    @Test
    fun theTeensLinesReadByWhatWasDone() {
        assertEquals("Luz watered 3 plots.", teenChoreMorningLine("Luz", ChoreResult(Chore.WATER_CROPS, 3)))
        assertEquals("Luz fed 2 animals.", teenChoreMorningLine("Luz", ChoreResult(Chore.FEED_ANIMALS, 2)))
        assertEquals(
            "Luz fed 1 animal, 2 without feed.",
            teenChoreMorningLine("Luz", ChoreResult(Chore.FEED_ANIMALS, 1, 2)),
        )
        assertEquals(
            "Luz found the crops already watered.",
            teenChoreMorningLine("Luz", ChoreResult(Chore.WATER_CROPS, 0)),
        )
    }

    // The night.

    @Test
    fun theSeasonsFirstNightShowsSchoolFees() = runTest {
        setUp(kid(), kid(2, "Nico"), day = 29)
        human { it.copy(cash = 10_000) }
        val world = world()
        game.act(Action.Sleep)

        val fee = world.ui.night?.today?.singleOrNull { it.label == "School fees" }
        assertNotNull(fee)
        assertEquals(-2 * engine.inflated(300), fee.amount)
    }

    private companion object {
        val HOUSE_DOOR = Tile(6, 2)
    }
}
