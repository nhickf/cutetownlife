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
import com.creativegrpcx.cutetownlife.core.sim.Family
import com.creativegrpcx.cutetownlife.core.sim.Future
import com.creativegrpcx.cutetownlife.core.sim.Notice
import com.creativegrpcx.cutetownlife.core.sim.NoticeFrom
import com.creativegrpcx.cutetownlife.core.sim.NoticeKind
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Placement
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Plot
import com.creativegrpcx.cutetownlife.core.sim.RingTier
import com.creativegrpcx.cutetownlife.core.sim.Spouse
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.letterPesos
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.ui.pesos
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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
 * The young adult's choice on screen (CTL-972, D-1304): the choice card the morning a child turns YOUNG_ADULT, Later
 * and the talk box's Future, both choices, the helper's chore, the moved-out child gone from home and in People, the
 * Family thread, the letter's night and morning lines. Luz came home on day 38 a teen (2), so day 150 is her first
 * morning as a young adult.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class YoungAdultViewModelTest {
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

    private fun luz() = Child("child-1", "Luz", Pronoun.SHE, GameDate(38), true, 2)

    private fun setUp(vararg kids: Child, day: Int = 150) {
        fake.update { it.copy(date = GameDate(day)) }
        human {
            it.copy(
                spouse = Spouse("ivy", engine.date, RingTier.SIMPLE, movedIn = true),
                strayAnswered = true,
                family = Family(kids.toList()),
                cash = 20_000,
                furniture = it.furniture.copy(
                    placed = it.furniture.placed + Placement(FurnitureKind.CHILD_BED, 1, 3),
                ),
            )
        }
    }

    private fun planted(plots: Int) = human {
        it.copy(
            plots = it.plots.mapIndexed { index, plot ->
                if (index < plots) Plot.Growing(ItemIds.TOMATO, 1, false, 10, 20, 0) else plot
            },
        )
    }

    private suspend fun TestScope.home(clock: Clock = Clock.at(16, 0)): WorldViewModel {
        fake.act(Action.Wait(clock.minutes - player.clock.minutes))
        game.sent.clear()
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

    /** Sleeps through the night before day 150 and puts the night and morning cards away. */
    private suspend fun TestScope.wokeAsYoungAdult(): WorldViewModel {
        setUp(luz(), day = 149)
        val world = home()
        game.act(Action.Sleep)
        assertNotNull(world.ui.night)
        assertNull(world.ui.futureChoice, "not over the night summary")
        world.onAction(WorldAction.DismissNight)
        world.ui.landfall?.let { world.onAction(WorldAction.DismissLandfall) }
        assertNotNull(world.ui.morning)
        assertTrue("Luz is a young adult now." in world.ui.morning!!.today, "the stage-up line shows")
        assertNull(world.ui.futureChoice, "not over the morning card")
        world.onAction(WorldAction.DismissMorning)
        game.sent.clear()
        return world
    }

    // The card.

    @Test
    fun theCardWaitsForTheNightAndMorningCardsThenAsks() = runTest {
        val world = wokeAsYoungAdult()
        val card = assertNotNull(world.ui.futureChoice)
        assertEquals("child-1", card.childId)
        assertEquals("Luz is a young adult now.", card.headline)
        assertEquals("Stay and help at home, or a life of her own in the village?", card.question)
        assertEquals(listOf("Later", "Help at home", "Own life"), listOf(card.later, card.help, card.ownLife))
        assertFalse(card.confirming)
        assertTrue(world.ui.holdsWalking)
    }

    @Test
    fun theCardWaitsForTheArrivalCard() = runTest {
        val arriving = Child("child-2", "Tala", Pronoun.SHE, GameDate(150), true, 1)
        setUp(luz(), arriving)
        val world = home()
        assertNotNull(world.ui.childArrival)
        assertNull(world.ui.futureChoice)
        world.onAction(WorldAction.WelcomeChild)
        assertEquals("child-1", world.ui.futureChoice?.childId)
    }

    @Test
    fun noCardOnALaterMorningOrForAChosenChild() = runTest {
        setUp(luz(), day = 151)
        assertNull(home().ui.futureChoice)
        setUp(luz().copy(future = Future.HELPER))
        assertNull(home().ui.futureChoice)
    }

    @Test
    fun laterPutsTheChoiceOnTheTalkBoxsFuture() = runTest {
        setUp(luz())
        val world = home()
        world.onAction(WorldAction.FutureLater)
        assertNull(world.ui.futureChoice)
        assertTrue(game.sent.isEmpty(), "Later sends nothing")

        val tile = world.ui.homeChildren.single().tile
        world.onAction(WorldAction.Moved(Tile(tile.x + 1, tile.y)))
        world.onAction(WorldAction.Use)
        assertEquals("Future", world.ui.talk?.future)
        assertEquals("Young adult", world.ui.talk?.role)

        world.onAction(WorldAction.OpenFuture)
        assertNull(world.ui.talk, "the talk ends")
        assertEquals("child-1", world.ui.futureChoice?.childId)
    }

    @Test
    fun helpAtHomeSendsChooseFutureAndToasts() = runTest {
        val world = wokeAsYoungAdult()
        world.onAction(WorldAction.FutureHelp)
        assertEquals(listOf<Action>(Action.ChooseFuture("child-1", Future.HELPER)), game.sent.toList())
        assertNull(world.ui.futureChoice)
        assertEquals("Luz will stay and help at home.", world.ui.toast?.message)
        assertEquals(Future.HELPER, player.family.children.single().future)
    }

    @Test
    fun ownLifeAsksFirstThenSendsChooseFuture() = runTest {
        val world = wokeAsYoungAdult()
        world.onAction(WorldAction.FutureOwnLife)
        val confirm = assertNotNull(world.ui.futureChoice)
        assertTrue(confirm.confirming)
        assertEquals("Luz moves out tonight. She'll write each season.", confirm.confirm)
        assertTrue(game.sent.isEmpty(), "asks first")

        world.onAction(WorldAction.FutureCancelOwnLife)
        assertFalse(world.ui.futureChoice!!.confirming)
        world.onAction(WorldAction.FutureOwnLife)
        world.onAction(WorldAction.Back)
        assertFalse(world.ui.futureChoice!!.confirming, "Back goes back to the choices")

        world.onAction(WorldAction.FutureOwnLife)
        world.onAction(WorldAction.FutureConfirmOwnLife)
        assertEquals(listOf<Action>(Action.ChooseFuture("child-1", Future.OWN_LIFE)), game.sent.toList())
        assertNull(world.ui.futureChoice)
        assertEquals("Luz moves out tonight.", world.ui.toast?.message)
    }

    // The helper.

    @Test
    fun aHelpersTalkBoxHasChoreAndTheSheetSaysTheFullChore() = runTest {
        setUp(luz().copy(future = Future.HELPER))
        planted(2)
        val world = talking()
        val talk = assertNotNull(world.ui.talk)
        assertEquals("Helper", talk.role)
        assertEquals("Chore", talk.chore)
        assertNull(talk.future)

        world.onAction(WorldAction.OpenChore)
        val sheet = assertNotNull(world.ui.choreSheet)
        assertEquals("A chore for Luz", sheet.title)
        assertEquals("Does every plot left", sheet.note)
        assertNull(sheet.blocked)
        world.onAction(WorldAction.AskChore)
        assertEquals(listOf<Action>(Action.SetChore(Chore.WATER_CROPS, true, "child-1")), game.sent.toList())
    }

    @Test
    fun theMorningCardSaysWhatTheHelperDid() = runTest {
        setUp(luz().copy(future = Future.HELPER, chore = Chore.WATER_CROPS, choreEveryDay = true))
        planted(6)
        val world = world()
        game.act(Action.Sleep)
        val result = assertNotNull(player.morning?.teenChores?.single(), "the helper's chore ran at 06:00")
        assertTrue(result.done == 6 || engine.weather == com.creativegrpcx.cutetownlife.core.sim.Weather.RAIN)
        assertTrue(teenChoreMorningLine("Luz", result) in world.ui.morning!!.today, world.ui.morning!!.today.toString())
    }

    // Moving out.

    @Test
    fun aMovedOutChildIsntAtHomeAndPeopleSaysWhereTheyLive() = runTest {
        setUp(luz().copy(future = Future.OWN_LIFE, movedOutOn = 150), day = 152)
        val world = home()
        assertTrue(world.ui.homeChildren.isEmpty())

        val row = engine.familyRows(player).single { it.childId == "child-1" }
        assertEquals("Lives in the village · since Rainy 10", row.line)
        val profile = assertNotNull(engine.childProfile(player, "child-1"))
        assertEquals("Lives in the village · since Rainy 10", profile.school?.future)
    }

    @Test
    fun theProfileSaysTheFutureLine() = runTest {
        setUp(luz())
        assertEquals("Not chosen yet: helper or her own life", engine.childProfile(player, "child-1")?.school?.future)
        setUp(luz().copy(future = Future.HELPER))
        assertEquals("Helps at home", engine.childProfile(player, "child-1")?.school?.future)
        assertEquals("Helper · Young adult", engine.familyRows(player).single { it.childId == "child-1" }.line)
    }

    // Messages, the night and the morning.

    @Test
    fun theFamilyThreadSaysTheNoticesByPronoun() = runTest {
        setUp(luz().copy(future = Future.OWN_LIFE, movedOutOn = 150), day = 169)
        human {
            it.copy(
                inbox = listOf(
                    Notice(150, NoticeFrom.FAMILY, NoticeKind.MOVED_OUT, listOf("child-1", "Luz")),
                    Notice(169, NoticeFrom.FAMILY, NoticeKind.FAMILY_LETTER, listOf("child-1", "Luz", "300")),
                ),
            )
        }
        val messages = phoneMessages(player, NoticeFrom.FAMILY)
        val thread = messages.threads.single()
        assertEquals(NoticeFrom.FAMILY, thread.from)
        assertEquals("Family", thread.title)
        assertEquals("F", thread.initial)
        assertEquals(
            listOf("Luz moved into her own home in the village.", "A letter from Luz with ₱300. She sends her love."),
            thread.days.flatMap { day -> day.bubbles.map { it.text } },
        )
        assertEquals(NoticeFrom.FAMILY, messages.open)
    }

    @Test
    fun aSeasonsLetterReadsInTheNightSummaryAndTheMorningCard() = runTest {
        setUp(luz().copy(future = Future.OWN_LIFE, movedOutOn = 150), day = 168)
        val world = world()
        game.act(Action.Sleep)

        val letter = engine.letterPesos()
        val line = world.ui.night?.today?.singleOrNull { it.label == "Letter from Luz" }
        assertNotNull(line, world.ui.night?.today.toString())
        assertEquals(letter, line.amount)
        assertNull(world.ui.night?.today?.firstOrNull { it.label == "Family letter" })
        assertEquals("A letter from Luz with ${pesos(letter)}.", world.ui.morning?.today?.first())
    }

    private companion object {
        val HOUSE_DOOR = Tile(6, 2)
    }
}
