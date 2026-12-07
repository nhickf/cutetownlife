package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.MoneyFlow
import com.creativegrpcx.cutetownlife.core.sim.Notice
import com.creativegrpcx.cutetownlife.core.sim.NoticeFrom
import com.creativegrpcx.cutetownlife.core.sim.NoticeKind
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Request
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.ui.text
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

/** Requests on screen (CTL-866, D-903): the jobs board's tabs, the phone's, the mark and Give, on the real engine. */
@OptIn(ExperimentalCoroutinesApi::class)
class RequestsViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    /** The fake repository, recording every action the screen sends the engine. */
    private class Recording(private val fake: FakeGameRepository) : GameRepository by fake {
        val sent = mutableListOf<Action>()

        override suspend fun act(action: Action): Outcome? {
            // Today's auto-claim (CTL-880) is not what these tests send.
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

    private fun hold(itemId: String, count: Long) =
        human { it.copy(inventory = it.inventory.add(itemId, count, engine.date)) }

    /** Puts a request from each of [requesters] on the board (ids 1, 2, ...): [count] kg tomato for ₱300, due in 2 days. */
    private fun post(vararg requesters: String, count: Long = 5, takenBy: String? = null) = fake.update { s ->
        val posted = requesters.mapIndexed { i, who ->
            Request(
                id = i + 1,
                requester = who,
                itemId = ItemIds.TOMATO,
                count = count,
                pay = 300,
                postedOn = s.date.day,
                dueDay = s.date.day + 2,
                takenBy = takenBy,
            )
        }
        s.copy(requests = posted, nextRequestId = posted.size + 1)
    }

    private suspend fun waitUntil(clock: Clock) {
        fake.act(Action.Wait(clock.minutes - player.clock.minutes))
        game.sent.clear()
    }

    /** Beside the jobs board with its sheet open. */
    private fun WorldViewModel.openBoard() {
        onAction(WorldAction.Moved(BY_THE_BOARD))
        assertEquals(Verb.Jobs, ui.inReach?.verb)
        onAction(WorldAction.Use)
        assertNotNull(ui.jobs)
    }

    @Test
    fun theBoardHasJobsRequestsAndMineTabs() = runTest {
        post("mel", "teddy")
        val world = world()
        world.openBoard()
        val board = assertNotNull(world.ui.jobs)
        assertEquals(JobsTab.Jobs, board.tab, "the board opens on Jobs")
        assertTrue(board.rows.isNotEmpty())
        val requests = assertNotNull(board.requests)
        assertEquals("Mine (0)", requests.mineLabel)
        assertEquals(NO_MY_REQUESTS, requests.mineEmpty)

        world.onAction(WorldAction.ChooseJobsTab(JobsTab.Requests))
        assertEquals(JobsTab.Requests, world.ui.jobs?.tab)
        val card = world.ui.jobs!!.requests!!.open.first()
        assertEquals("Mel", card.name)
        assertEquals("mel", card.look)
        assertEquals("Bring 5 kg tomato", card.title)
        assertEquals("₱300", card.pay)
        assertEquals("You have 0", card.have)
        assertEquals("2 days left", card.left)
        assertTrue(card.canTake)
        assertNull(card.takeBlocked)
        assertEquals(listOf("mel", "teddy"), world.ui.jobs!!.requests!!.open.map { it.requester })

        world.onAction(WorldAction.ChooseJobsTab(JobsTab.Mine))
        assertEquals(JobsTab.Mine, world.ui.jobs?.tab)
    }

    @Test
    fun anEmptyBoardSaysSo() = runTest {
        fake.update { it.copy(requests = emptyList()) }
        val world = world()
        world.openBoard()
        assertEquals(NO_OPEN_REQUESTS, world.ui.jobs?.requests?.openEmpty)
    }

    @Test
    fun takeMovesARequestToMineAndDropPutsItBack() = runTest {
        post("mel")
        val world = world()
        world.openBoard()
        world.onAction(WorldAction.ChooseJobsTab(JobsTab.Requests))
        world.onAction(WorldAction.TakeRequest(1))
        assertEquals(listOf<Action>(Action.TakeRequest(1)), game.sent)
        assertEquals(player.id, engine.requests.single().takenBy)
        assertEquals("Taken: Bring 5 kg tomato for Mel.", world.ui.toast?.message)
        assertEquals(ToastType.Positive, world.ui.toast?.type)
        val requests = assertNotNull(world.ui.jobs?.requests)
        assertTrue(requests.open.isEmpty())
        assertEquals("Mine (1)", requests.mineLabel)
        val mine = requests.mine.single()
        assertTrue(mine.mine)
        assertFalse(mine.canTake)

        world.onAction(WorldAction.DropRequest(1))
        assertNull(engine.requests.single().takenBy)
        assertEquals("Mine (0)", world.ui.jobs?.requests?.mineLabel)
        assertEquals(1, world.ui.jobs?.requests?.open?.size)
    }

    @Test
    fun takeIsDisabledPastTheCap() = runTest {
        post("mel", "teddy", "rudy", "carmen")
        val world = world()
        world.openBoard()
        (1..3).forEach { world.onAction(WorldAction.TakeRequest(it)) }
        val requests = assertNotNull(world.ui.jobs?.requests)
        assertEquals("Mine (3)", requests.mineLabel)
        val last = requests.open.single()
        assertFalse(last.canTake)
        assertEquals("You have 3 requests", last.takeBlocked)

        // The engine refuses it too, and the toast says why.
        world.onAction(WorldAction.TakeRequest(4))
        assertEquals("You have 3 requests: finish or drop one first.", world.ui.toast?.message)
        assertEquals(ToastType.Warning, world.ui.toast?.type)
    }

    @Test
    fun theDaysLeftLine() = runTest {
        post("mel")
        val world = world()
        world.openBoard()
        fun left() = world.ui.jobs!!.requests!!.open.single().left
        assertEquals("2 days left", left())
        fake.update { s -> s.copy(requests = s.requests.map { it.copy(dueDay = s.date.day + 1) }) }
        assertEquals("Due tomorrow", left())
        fake.update { s -> s.copy(requests = s.requests.map { it.copy(dueDay = s.date.day) }) }
        assertEquals("Due today", left())
    }

    @Test
    fun thePhonesMarketBoardHasARequestsTabWithTake() = runTest {
        post("mel")
        val world = world()
        world.onAction(WorldAction.OpenPhone)
        world.onAction(WorldAction.OpenPhoneApp(PhoneApp.MarketBoard))
        world.onAction(WorldAction.SelectMarketTab(PhoneMarketTab.Requests))
        val market = assertNotNull((world.ui.phone as PhoneSheet.MarketApp).market)
        assertEquals(PhoneMarketTab.Requests, market.tab)
        assertEquals("Bring 5 kg tomato", market.requests?.open?.single()?.title)

        world.onAction(WorldAction.TakeRequest(1))
        assertEquals(player.id, engine.requests.single().takenBy)
        val after = (world.ui.phone as PhoneSheet.MarketApp).market
        assertEquals("Mel", after.requests?.mine?.single()?.name)
    }

    @Test
    fun theMarkFloatsOverOpenRequestersAndYourRequester() = runTest {
        post("mel", "teddy")
        val world = world()
        assertEquals(setOf("mel", "teddy"), world.ui.requestMarks)

        fake.act(Action.TakeRequest(1))
        assertEquals(setOf("mel", "teddy"), world.ui.requestMarks, "Mel keeps hers: you took it")

        // At the cap only your own requesters keep the mark: nothing else can be taken.
        post("mel", "teddy", "rudy", "carmen")
        (1..3).forEach { fake.act(Action.TakeRequest(it)) }
        assertEquals(setOf("mel", "teddy", "rudy"), world.ui.requestMarks)
    }

    @Test
    fun giveComesFirstInTheTalkBoxOnlyWithTheItems() = runTest {
        post("pilar")
        fake.act(Action.TakeRequest(1))
        waitUntil(Clock.at(8, 0))
        val world = world()
        world.onAction(WorldAction.Moved(BESIDE_PILAR))
        world.onAction(WorldAction.Use)
        val talk = assertNotNull(world.ui.talk)
        assertNull(talk.give, "no tomatoes in the bag: no Give")

        world.onAction(WorldAction.CloseSheet)
        hold(ItemIds.TOMATO, 4)
        world.onAction(WorldAction.Use)
        assertNull(world.ui.talk?.give, "4 of 5 isn't enough")

        world.onAction(WorldAction.CloseSheet)
        hold(ItemIds.TOMATO, 1)
        world.onAction(WorldAction.Use)
        assertEquals("Give 5 kg tomato", world.ui.talk?.give)
        assertEquals(1, world.ui.talk?.giveRequest)
    }

    @Test
    fun givingFinishesTheRequestWithFloatsAndAToast() = runTest {
        post("pilar")
        fake.act(Action.TakeRequest(1))
        hold(ItemIds.TOMATO, 6)
        waitUntil(Clock.at(8, 0))
        val world = world()
        world.onAction(WorldAction.Moved(BESIDE_PILAR))
        world.onAction(WorldAction.Use)
        game.sent.clear()
        val cash = player.cash
        val points = player.friendship.getValue("pilar").points

        world.onAction(WorldAction.GiveRequest(1))
        assertEquals(listOf<Action>(Action.FinishRequest(1)), game.sent)
        assertTrue(engine.requests.isEmpty())
        assertEquals(cash + 300, player.cash)
        assertEquals(300, player.flowsToday[MoneyFlow.REQUEST_PAY])
        assertEquals(1, player.inventory.count(ItemIds.TOMATO))
        assertEquals(points + engine.tunables.friendship.request, player.friendship.getValue("pilar").points)
        assertEquals("Request done: Grandma Pilar paid ₱300.", world.ui.toast?.message)
        assertEquals(ToastType.Positive, world.ui.toast?.type)

        val talk = assertNotNull(world.ui.talk, "the talk box stays open")
        assertNull(talk.give)
        val done = assertNotNull(talk.done)
        assertEquals("₱300", done.pay)
        assertEquals("+1 heart", done.hearts)
        assertEquals(REQUEST_THANKS, talk.line)
        val floats = assertNotNull(world.ui.feedback).floats
        assertTrue(floats.any { it.kind == FloatKind.Money && it.amount == 300L })
        assertTrue(floats.any { it.kind == FloatKind.Xp })
        assertFalse("pilar" in world.ui.requestMarks, "the mark goes once it's done")
    }

    @Test
    fun theMorningCardSaysAnExpiredRequestWentElsewhere() = runTest {
        post("mel")
        fake.act(Action.TakeRequest(1))
        fake.update { s -> s.copy(requests = s.requests.map { it.copy(dueDay = s.date.day) }) }
        val world = world()
        game.act(Action.Sleep)
        world.onAction(WorldAction.DismissNight)
        val morning = assertNotNull(world.ui.morning)
        assertEquals("Mel found her tomato elsewhere.", morning.today.first())
        assertTrue(engine.requests.none { it.id == 1 }, "it left the board")
    }

    @Test
    fun theMorningLineReadsOnlyTodaysExpiryNotices() {
        val card = MorningCard("Dry 3 · Wed", WeatherIcon.Clear, "Clear", listOf("a", "b", "c"))
        val today = Notice(3, NoticeFrom.VILLAGE_HALL, NoticeKind.REQUEST_EXPIRED, listOf("ramon", "egg"))
        val old = today.copy(day = 2, args = listOf("mel", "tomato"))
        val other = Notice(3, NoticeFrom.VILLAGE_HALL, NoticeKind.FESTIVAL_TOMORROW, emptyList())
        val player = engineFree().copy(inbox = listOf(old, today, other))
        val shown = card.withExpiredRequests(player, 3)
        assertEquals(listOf("Ramon found his egg elsewhere.", "a", "b"), shown.today)
        assertEquals(today.text(), shown.today.first())
        assertEquals(card, card.withExpiredRequests(player, 4))
    }

    private fun engineFree(): Player = fake.game.value!!.player

    private companion object {
        val BY_THE_BOARD = Tile(16, 1)
        val BESIDE_PILAR = Tile(2, 3)
    }
}
