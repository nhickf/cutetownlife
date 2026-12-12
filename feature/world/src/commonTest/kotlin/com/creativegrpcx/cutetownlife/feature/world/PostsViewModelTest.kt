package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.data.NewGame
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Job
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Post
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.postShiftPay
import com.creativegrpcx.cutetownlife.core.sim.xp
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
 * The Village Watch and Health Worker on screen (CTL-968): the Offices sheet's Posts section, the jobs board's post
 * card and its shift card, the night summary's Fund pay and village lines, Today in the village and People.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PostsViewModelTest {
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

    /** A farmer on day 40, 10:00 (the Hall is open), with a full Village Fund. */
    @BeforeTest
    fun aNewFarmer() = runTest {
        fake.newGame(1, NewGame(role = Role.FARMER))
        fake.update { it.copy(date = GameDate(40), villageFund = 10_000) }
        human { it.copy(clock = Clock.at(10, 0), stamina = 500, cash = 1_000) }
    }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val player get() = fake.game.value!!.player
    private val engine get() = fake.game.value!!.state

    private fun human(change: (Player) -> Player) = fake.update { s ->
        s.copy(players = s.players.map { if (it.human) change(it) else it })
    }

    private suspend fun at(clock: Clock) {
        game.act(Action.Wait(clock.minutes - player.clock.minutes))
        game.sent.clear()
    }

    /** Into the ore row (the test's Village Hall), by the chief desk, the Offices sheet open. */
    private fun WorldViewModel.openOffices() {
        onAction(WorldAction.Moved(ORE_ROW_DOOR))
        onAction(WorldAction.Moved(BY_THE_DESK))
        assertTrue(ui.officesButton, "the desk shows the Offices button")
        onAction(WorldAction.OpenOffices)
    }

    /** Beside the jobs board with its sheet open. */
    private fun WorldViewModel.openBoard() {
        onAction(WorldAction.Moved(BY_THE_BOARD))
        assertEquals(Verb.Jobs, ui.inReach?.verb)
        onAction(WorldAction.Use)
        assertNotNull(ui.jobs)
    }

    private fun WorldViewModel.postRow(post: Post) = assertNotNull(ui.offices).posts.single { it.post == post }

    // ---- The Offices sheet's Posts ------------------------------------------------------------------------------

    @Test
    fun theOfficesSheetListsBothPostsWithTheirVillagersAndApplyDisabledBelowTheReputation() = runTest {
        human { it.copy(reputation = 3) }
        val world = world()
        world.openOffices()
        val watch = world.postRow(Post.WATCH)
        assertEquals("Village Watch", watch.title)
        assertEquals("Night patrols keep thieves away. ₱300 a shift from the Fund.", watch.line)
        assertEquals("Reputation 5 needed", watch.need)
        assertEquals("Tomas", watch.holders)
        val apply = assertNotNull(watch.apply)
        assertFalse(apply.enabled)
        assertEquals("Reputation 5 needed (you have 3)", apply.why)
        assertNull(watch.leave)
        val health = world.postRow(Post.HEALTH_WORKER)
        assertEquals("Health Worker", health.title)
        assertEquals("A morning or afternoon at the health desk keeps colds away.", health.line)
        assertEquals("Ivy", health.holders)

        world.onAction(WorldAction.ApplyForPost(Post.WATCH))
        assertTrue(game.sent.none { it is Action.ApplyForPost }, "a Disabled Apply sends nothing")
        assertEquals("Reputation 5 needed (you have 3)", world.ui.toast?.message)
        assertEquals(ToastType.Warning, world.ui.toast?.type)
    }

    @Test
    fun applyJoinsThePostThenLeaveAsksFirst() = runTest {
        human { it.copy(reputation = 6) }
        val world = world()
        world.openOffices()
        assertTrue(assertNotNull(world.postRow(Post.WATCH).apply).enabled)

        world.onAction(WorldAction.ApplyForPost(Post.WATCH))
        assertEquals(listOf<Action>(Action.ApplyForPost(Post.WATCH)), game.sent.filter { it is Action.ApplyForPost })
        assertEquals(Post.WATCH, player.post)
        assertEquals("You joined the Village Watch. Patrols start at 18:00.", world.ui.toast?.message)
        val watch = world.postRow(Post.WATCH)
        assertEquals("Tomas and you", watch.holders)
        assertNull(watch.apply)
        assertEquals(LEAVE_BUTTON, watch.leave?.label)
        val other = assertNotNull(world.postRow(Post.HEALTH_WORKER).apply)
        assertFalse(other.enabled)
        assertEquals("One post at a time", other.why)

        // Leave asks; Back keeps the post.
        world.onAction(WorldAction.AskLeavePost(Post.WATCH))
        val card = assertNotNull(world.ui.leavePost)
        assertEquals("Leave the Village Watch?", card.title)
        world.onAction(WorldAction.Back)
        assertNull(world.ui.leavePost)
        assertEquals(Post.WATCH, player.post)
        assertTrue(game.sent.none { it == Action.LeavePost })

        world.onAction(WorldAction.AskLeavePost(Post.WATCH))
        world.onAction(WorldAction.ConfirmLeavePost(leave = true))
        assertNull(world.ui.leavePost)
        assertTrue(Action.LeavePost in game.sent)
        assertNull(player.post)
        assertEquals("You left the Village Watch.", world.ui.toast?.message)
        assertEquals("Tomas", world.postRow(Post.WATCH).holders)
    }

    @Test
    fun anotherPlayersPostIsNamedWithTheVillager() = runTest {
        val other = engine.players.first { !it.human }
        fake.update { s ->
            s.copy(
                players = s.players.map {
                    if (it.id ==
                        other.id
                    ) {
                        it.copy(post = Post.HEALTH_WORKER)
                    } else {
                        it
                    }
                },
            )
        }
        val world = world()
        world.openOffices()
        assertEquals("Ivy and ${other.name}", world.postRow(Post.HEALTH_WORKER).holders)
    }

    // ---- The jobs board ---------------------------------------------------------------------------------------

    @Test
    fun withoutAPostTheBoardHasNoPostCard() = runTest {
        val world = world()
        world.openBoard()
        assertNull(assertNotNull(world.ui.jobs).post)
        assertTrue(world.ui.jobs!!.rows.none { it.job == Job.WATCH_PATROL || it.job == Job.HEALTH_DESK })
    }

    @Test
    fun theWatchsCardComesFirstAndItsShiftPaysFromTheFundInPublicServiceXp() = runTest {
        human { it.copy(post = Post.WATCH) }
        at(Clock.at(17, 30))
        val world = world()
        world.openBoard()
        val board = assertNotNull(world.ui.jobs)
        val card = assertNotNull(board.post)
        assertEquals(card, board.allRows.first())
        assertEquals(Job.WATCH_PATROL, card.job)
        assertEquals("Watch patrol", card.name)
        assertEquals(listOf("18:00"), card.starts.map { it.time })
        assertEquals("${pesos(engine.postShiftPay())} from the Fund", card.pay)
        assertTrue(card.cost.endsWith("Public Service XP"), card.cost)
        assertEquals("Wait 30 min, then work", card.button)

        val xp = player.xp(Skill.PUBLIC_SERVICE)
        world.onAction(WorldAction.WorkJob(Job.WATCH_PATROL))
        assertEquals(listOf(Action.Wait(30), Action.WorkShift(Job.WATCH_PATROL)), game.sent)
        assertEquals(engine.postShiftPay(), player.postPayDue)
        val shift = assertNotNull(world.ui.shift)
        assertEquals("Watch patrol", shift.job)
        assertEquals("+${pesos(engine.postShiftPay())} tonight from the Fund", shift.pay)
        assertEquals("+${player.xp(Skill.PUBLIC_SERVICE) - xp} Public service XP", shift.xp)
    }

    @Test
    fun theHealthDesksCardWaitsForOneOClock() = runTest {
        human { it.copy(post = Post.HEALTH_WORKER) }
        val world = world()
        world.openBoard()
        val card = assertNotNull(assertNotNull(world.ui.jobs).post)
        assertEquals("Health desk", card.name)
        assertEquals(listOf("08:00", "13:00"), card.starts.map { it.time })
        assertEquals(listOf(true, false), card.starts.map { it.past })
        assertEquals("Wait 180 min, then work", card.button)
        assertTrue(card.cost.endsWith("· Health XP"), card.cost) // CTL-1023
    }

    // ---- The night, Today and People ----------------------------------------------------------------------------

    @Test
    fun theNightSummaryNamesTheFundPayAndTheWatch() = runTest {
        human { it.copy(post = Post.WATCH) }
        at(Clock.at(18, 0))
        val world = world()
        game.act(Action.WorkShift(Job.WATCH_PATROL))
        game.act(Action.Sleep)
        val night = assertNotNull(world.ui.night)
        val pay = night.today.single { it.label == "Watch shift (Fund)" }
        assertEquals(engine.postShiftPay(), pay.amount)
        assertTrue(night.today.none { it.label == "Honorarium" }, "the pay isn't an honorarium too")
        assertEquals(night.total.amount, night.moneyLines.sumOf { it.amount ?: 0L })
        assertTrue(night.village.any { it.label == "The Watch was on duty: no thefts tonight." })
    }

    @Test
    fun anOrdinaryNightHasNoPostLines() = runTest {
        val world = world()
        game.act(Action.Sleep)
        val night = assertNotNull(world.ui.night)
        assertTrue(night.today.none { it.label.endsWith("(Fund)") })
        assertTrue(night.village.isEmpty())
    }

    @Test
    fun todayInTheVillageNamesTheShiftWhileItIsUnworked() = runTest {
        assertTrue(engine.villageToday(player).none { it.startsWith("Your Watch shift") })
        human { it.copy(post = Post.WATCH) }
        assertTrue("Your Watch shift: 18:00" in engine.villageToday(player))
        at(Clock.at(18, 0))
        game.act(Action.WorkShift(Job.WATCH_PATROL))
        assertTrue(engine.villageToday(player).none { it.startsWith("Your Watch shift") })
    }

    @Test
    fun peopleShowsYourPost() = runTest {
        assertNull(engine.phonePeople(player, PeopleTab.All, null).you)
        human { it.copy(post = Post.WATCH) }
        assertEquals("You · Village Watch", engine.phonePeople(player, PeopleTab.All, null).you)
        assertNull(engine.phonePeople(player, PeopleTab.Shops, null).you)
    }

    private companion object {
        val ORE_ROW_DOOR = Tile(11, 0)
        val BY_THE_DESK = Tile(6, 2)
        val BY_THE_BOARD = Tile(16, 1)
    }
}
