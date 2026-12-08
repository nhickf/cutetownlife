package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.Villagers
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Friendship
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.friendshipWith
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.ui.SceneSpeaker
import com.creativegrpcx.cutetownlife.core.ui.heartScene
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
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

/** Heart events on screen (CTL-896, D-1302): the talk box's offer, the scene, what it sends, the profile. */
@OptIn(ExperimentalCoroutinesApi::class)
class HeartScenesViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    /** The fake repository, recording every action the screen sends the engine. */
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

    /** Pilar at [points], already talked to today (so opening the box sends nothing), with [seen] events. */
    private fun pilarAt(points: Int, seen: Set<Int> = emptySet()) = human {
        val friendship = Friendship(points, met = true, talkedOn = engine.date.day, heartEventsSeen = seen)
        it.copy(friendship = it.friendship + ("pilar" to friendship))
    }

    /** 08:00, the talk box open with Grandma Pilar (she stands at tile (3, 3)). */
    private suspend fun TestScope.talkingToPilar(): WorldViewModel {
        fake.act(Action.Wait(3 * 60 - player.clock.minutes))
        val world = world()
        world.onAction(WorldAction.Moved(Tile(2, 3)))
        world.onAction(WorldAction.Use)
        assertNotNull(world.ui.talk, "the talk box is open")
        game.sent.clear()
        return world
    }

    @Test
    fun theOfferShowsOnlyWhileAnEventIsDue() = runTest {
        pilarAt(150)
        val world = talkingToPilar()
        assertNull(world.ui.talk?.heart, "1 heart: nothing due yet")

        pilarAt(200)
        val offer = assertNotNull(world.ui.talk?.heart, "2 hearts: the 2-heart event is due")
        assertEquals("Grandma Pilar looks like she wants to talk.", offer.line)
        assertEquals("Spend time · 30 min", offer.button)
        assertNull(offer.blocked)

        pilarAt(250, seen = setOf(2))
        assertNull(world.ui.talk?.heart, "the 2-heart event seen, the 4-heart one not reached")

        pilarAt(450, seen = setOf(2))
        assertEquals(4, engine.heartSceneUi(player, "pilar", 1)?.threshold, "4 hearts reached: the next one")
    }

    @Test
    fun noOfferAfterTodaysEventAndTooLateByTheClock() = runTest {
        pilarAt(200)
        val world = talkingToPilar()
        human { it.copy(heartEventOn = engine.date.day) }
        assertNull(world.ui.talk?.heart, "one heart event a day")

        human { it.copy(heartEventOn = null) }
        val late = player.copy(clock = Clock(Clock.DAY_LENGTH - 20))
        assertEquals("Too late", engine.heartOffer(late, "pilar")?.blocked, "30 min would end past 02:00")
        assertNull(engine.heartOffer(player, "pilar")?.blocked)
    }

    @Test
    fun theSceneHasItsLinesAndBeatsAndHoldsTheWorld() = runTest {
        pilarAt(200)
        val world = talkingToPilar()
        world.onAction(WorldAction.StartHeartScene)
        val scene = assertNotNull(world.ui.heartScene)
        assertTrue(game.sent.isEmpty(), "nothing is sent until the scene ends")
        assertEquals(2, scene.threshold)
        assertEquals("Grandma Pilar", scene.name)
        assertEquals(player.name, scene.playerName)
        val words = assertNotNull(heartScene("pilar", 2))
        assertEquals(words, scene.scene)
        assertEquals("The plaza fountain, after the market closes", scene.scene.setting)
        assertEquals(SceneTint.Day, scene.tint, "08:00: no tint")
        assertTrue(world.ui.holdsWalking)

        // Other actions and the pause menu wait.
        world.onAction(WorldAction.OpenPause)
        assertNull(world.ui.pause)
        world.onAction(WorldAction.OpenGift)
        assertNull(world.ui.gift)

        val run = HeartSceneRun(scene.scene)
        words.opening.forEachIndexed { i, line ->
            val shown = assertIs<SceneShown.Line>(run.shown)
            assertEquals(line.text, shown.text)
            assertEquals(line.speaker, shown.speaker)
            assertNull(run.advance(), "line ${i + 1}")
        }
        val first = assertIs<SceneShown.Beat>(run.shown)
        assertEquals(words.beats[0].line, first.text)
        assertEquals(words.beats[0].replies, first.replies)
        assertNull(run.advance(), "a tap doesn't pass a beat")
        assertEquals(first, run.shown)
        assertNull(run.reply(0))
        assertIs<SceneShown.Beat>(run.shown)
        assertNull(run.reply(1))
        val closing = assertIs<SceneShown.Line>(run.shown)
        assertTrue(closing.closing)
        assertEquals(SceneSpeaker.VILLAGER, closing.speaker)
        assertEquals(words.closingBetter, closing.text, "the last reply was the better one")
        assertEquals(listOf(0, 1), run.advance(), "past the closing line: the replies to send")
        assertNull(run.advance(), "once")
    }

    @Test
    fun theOtherClosingAnswersTheOtherReply() {
        val words = assertNotNull(heartScene("pilar", 2))
        assertEquals(words.closingOther, words.shownAt(words.opening.size + 2, listOf(0, 0))?.text)
        assertNull(words.shownAt(words.opening.size + 3, listOf(0, 0)))
    }

    @Test
    fun finishingSendsTheRepliesAndFillsTheHearts() = runTest {
        pilarAt(200)
        val world = talkingToPilar()
        world.onAction(WorldAction.StartHeartScene)
        world.onAction(WorldAction.FinishHeartScene(listOf(0, 1)))

        assertEquals(listOf<Action>(Action.PlayHeartEvent("pilar", listOf(0, 1))), game.sent)
        assertNull(world.ui.heartScene)
        val talk = assertNotNull(world.ui.talk, "back in the talk box")
        assertEquals("+0.8", talk.spent?.heartsChange, "20 + 30 a better reply, both better")
        assertEquals("2 of 10", talk.hearts)
        assertNull(talk.heart, "seen, and one a day")
        assertEquals("Spent time with Grandma Pilar", world.ui.toast?.message)
        assertEquals(ToastType.Positive, world.ui.toast?.type)
        assertEquals(setOf(2), player.friendshipWith("pilar").heartEventsSeen)
        assertEquals(3 * 60 + 30, player.clock.minutes, "30 minutes on the clock")
    }

    @Test
    fun leavingAsksAndSendsNothing() = runTest {
        pilarAt(200)
        val world = talkingToPilar()
        world.onAction(WorldAction.StartHeartScene)

        world.onAction(WorldAction.Back)
        assertEquals(true, world.ui.heartScene?.leaving, "Back asks first")
        world.onAction(WorldAction.Back)
        assertEquals(false, world.ui.heartScene?.leaving, "Back again stays")

        world.onAction(WorldAction.LeaveHeartScene)
        world.onAction(WorldAction.ConfirmLeaveScene(leave = true))
        assertNull(world.ui.heartScene)
        assertTrue(game.sent.isEmpty())
        assertTrue(player.friendshipWith("pilar").heartEventsSeen.isEmpty())
        assertNotNull(world.ui.talk?.heart, "still due: another day, or now")
    }

    @Test
    fun theProfileSaysSeenNextAndLocked() = runTest {
        pilarAt(450, seen = setOf(2))
        val pilar = assertNotNull(Villagers.byId("pilar"))
        val rows = engine.personProfile(player, pilar).heartEvents
        assertEquals(listOf("2 hearts", "4 hearts", "6 hearts", "8 hearts", "10 hearts"), rows.map { it.title })
        assertEquals(listOf("Seen", "Next", "At 6 hearts", "At 8 hearts", "At 10 hearts"), rows.map { it.status })
    }

    @Test
    fun theTintFollowsTheClock() {
        assertEquals(SceneTint.Day, sceneTint(Clock(11 * 60)))
        assertEquals(SceneTint.Sunset, sceneTint(Clock(12 * 60)), "17:00")
        assertEquals(SceneTint.Dusk, sceneTint(Clock(14 * 60)), "19:00")
        assertEquals(SceneTint.Dusk, sceneTint(Clock(20 * 60)), "01:00")
    }
}
