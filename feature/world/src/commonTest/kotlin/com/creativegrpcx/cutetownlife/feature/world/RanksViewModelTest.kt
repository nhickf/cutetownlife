package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Notice
import com.creativegrpcx.cutetownlife.core.sim.NoticeFrom
import com.creativegrpcx.cutetownlife.core.sim.NoticeKind
import com.creativegrpcx.cutetownlife.core.sim.Plaque
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Post
import com.creativegrpcx.cutetownlife.core.sim.Rank
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.ui.text
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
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

/** Ranks by net worth on screen (CTL-994): the morning line, the notice in Messages, People's "You" row. */
@OptIn(ExperimentalCoroutinesApi::class)
class RanksViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    private val fake = FakeGameRepository()

    @BeforeTest
    fun openTheSlot() = runTest {
        fake.open(1)
        fake.update { s -> s.copy(players = s.players.map { if (it.human) it.copy(strayAnswered = true) else it }) }
    }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = fake, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val engine get() = fake.game.value!!.state
    private val player get() = fake.game.value!!.player

    private fun human(change: (Player) -> Player) {
        fake.update { s -> s.copy(players = s.players.map { if (it.human) change(it) else it }) }
    }

    @Test
    fun theMorningAfterARankSaysSoFirst() = runTest {
        human { it.copy(cash = 60_000) }
        val world = world()
        fake.act(Action.Sleep)
        assertEquals(Rank.KNOWN_AT_MARKET, player.rank)
        assertEquals("You're Known at the Market now: net worth ₱50,000.", world.ui.morning?.today?.first())
        assertTrue(world.ui.morning!!.today.size <= MORNING_LINES)
        // The same words in Messages.
        val notice = player.inbox.single { it.kind == NoticeKind.RANK_UP }
        assertEquals("You're Known at the Market now: net worth ₱50,000.", notice.text())
    }

    @Test
    fun theTycoonsMorningNamesThePlaqueOnce() = runTest {
        human { it.copy(cash = 1_200_000) }
        val world = world()
        fake.act(Action.Sleep)
        assertTrue(Plaque.TYCOON in player.plaques)
        val today = world.ui.morning!!.today
        assertEquals("Net worth ₱1,000,000. A plaque goes up in the Hall of Fame.", today.first())
        assertTrue(today.none { it.startsWith("A plaque for you") }, today.toString())
    }

    @Test
    fun noRankNoLine() = runTest {
        val world = world()
        fake.act(Action.Sleep)
        assertTrue(world.ui.morning!!.today.none { it.contains("net worth") || it.startsWith("Net worth") })
    }

    @Test
    fun peopleShowsYourRankPastNewcomer() = runTest {
        assertNull(engine.phonePeople(player, PeopleTab.All, null).you)
        human { it.copy(rank = Rank.ENTREPRENEUR) }
        assertEquals("You · Entrepreneur", engine.phonePeople(player, PeopleTab.All, null).you)
        human { it.copy(post = Post.WATCH) }
        assertEquals("You · Entrepreneur · Village Watch", engine.phonePeople(player, PeopleTab.All, null).you)
        assertNull(engine.phonePeople(player, PeopleTab.Shops, null).you)
    }

    @Test
    fun anOldNoticeWithoutPesosStillReads() {
        val notice = Notice(5, NoticeFrom.VILLAGE_HALL, NoticeKind.RANK_UP, listOf("NOPE"))
        assertEquals("Your net worth earned you a new rank.", notice.text())
    }
}
