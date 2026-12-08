package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Request
import com.creativegrpcx.cutetownlife.core.sim.RequestKind
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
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

/** Fix requests on screen (CTL-892, D-602, D-903): cards, Take, the Fix button, the hammer, the decals, the marks. */
@OptIn(ExperimentalCoroutinesApi::class)
class FixRequestsTest {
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

    private fun fix(
        id: Int,
        spot: String = "plaza-fence",
        who: String = "rudy",
        takenBy: String? = null,
        storm: Boolean = false,
        pay: Long = 450,
        daysLeft: Int = 3,
    ) = Request(
        id = id,
        kind = RequestKind.FIX,
        requester = who,
        itemId = "",
        count = 0,
        pay = pay,
        postedOn = engine.date.day,
        dueDay = engine.date.day + daysLeft,
        takenBy = takenBy,
        place = spot,
        storm = storm,
    )

    private fun board(vararg requests: Request) =
        fake.update { it.copy(requests = requests.toList(), nextRequestId = requests.size + 1) }

    private fun human(change: (Player) -> Player) = fake.update { s ->
        s.copy(players = s.players.map { if (it.human) change(it) else it })
    }

    @Test
    fun aFixCardNamesTheSpotTheCostThePayAndTheDays() {
        board(fix(1, "market-roof", "rudy", storm = true, pay = 450, daysLeft = 2), fix(2))
        val view = engine.requestsView(player)
        val card = view.open.first()
        assertEquals("Rudy", card.name)
        assertEquals("rudy", card.look)
        assertEquals("Fix the market roof", card.title)
        assertEquals("₱450", card.pay)
        assertEquals("1 h · 15 stamina · Labor", card.have)
        assertEquals("2 days left", card.left)
        assertTrue(card.fix)
        assertTrue(card.storm)
        assertFalse(card.ready)
        assertTrue(card.canTake)
        assertFalse(view.open.last().storm, "only a storm fix carries the tag")
    }

    @Test
    fun takeSendsTakeRequestAndTheCardMovesToMine() = runTest {
        board(fix(1))
        val world = world()
        world.onAction(WorldAction.Moved(Tile(16, 1)))
        world.onAction(WorldAction.Use)
        world.onAction(WorldAction.ChooseJobsTab(JobsTab.Requests))
        world.onAction(WorldAction.TakeRequest(1))
        assertEquals(listOf<Action>(Action.TakeRequest(1)), game.sent)
        val requests = assertNotNull(world.ui.jobs?.requests)
        assertEquals("Fix the plaza fence", requests.mine.single().title)
        assertEquals("Mine (1)", requests.mineLabel)
    }

    @Test
    fun theMarkIsOverEveryRequestersHeadAndGiveSkipsFix() {
        board(fix(1, takenBy = player.id), fix(2, "market-roof", "pilar"))
        assertEquals(setOf("pilar", "rudy"), engine.requestMarks(player))
        assertNull(engine.giveOffer(player, "pilar"))
        assertEquals("1 request on the board", engine.villageToday(player).first())
    }

    @Test
    fun fixVerbSaysFixOnlyAtYourOwnTakenSpot() {
        board(
            fix(1),
            fix(2, "market-roof", "pilar", takenBy = player.id),
            fix(3, "bridge-rail", "joel", takenBy = "someone"),
        )
        val open = engine.fixVerb(player, "plaza-fence")
        assertEquals(Verb.Fix, open.verb)
        assertEquals(Blocked("Not taken", "Take Rudy's request at the jobs board first."), open.blocked)
        val mine = engine.fixVerb(player, "market-roof")
        assertEquals(Verb.Fix, mine.verb)
        assertNull(mine.blocked)
        assertEquals("60 min · 15 stamina", mine.cost)
        assertEquals(Blocked("Taken", "Someone else is fixing this."), engine.fixVerb(player, "bridge-rail").blocked)
    }

    @Test
    fun fixVerbIsBlockedWhenTooTiredOrTooLate() {
        board(fix(1, takenBy = player.id))
        human { it.copy(stamina = 14) }
        assertEquals(Blocked("Too tired", "Fixing takes 15 stamina."), engine.fixVerb(player, "plaza-fence").blocked)
        human { it.copy(stamina = 100, clock = Clock.at(1, 30)) }
        assertEquals(
            Blocked("Too late", "Fixing takes 1 h; it's too late today."),
            engine.fixVerb(player, "plaza-fence").blocked,
        )
    }

    @Test
    fun theContextButtonIsFixOnlyAtTheTakenSpotAndSendsFinishRequest() = runTest {
        board(fix(1, takenBy = player.id), fix(2, "market-roof", "pilar"))
        val world = world()
        // Beside the open spot (the market roof): not in reach as Fix with a taken one, it says Not taken.
        world.onAction(WorldAction.Moved(Tile(7, 3)))
        assertEquals(Verb.Fix, world.ui.inReach?.verb)
        assertEquals("Not taken", world.ui.inReach?.blocked?.label)

        world.onAction(WorldAction.Moved(Tile(5, 1)))
        val reach = assertNotNull(world.ui.inReach)
        assertEquals(Verb.Fix, reach.verb)
        assertNull(reach.blocked)
        val cash = player.cash

        world.onAction(WorldAction.Use)
        assertEquals(
            listOf<Action>(Action.FinishRequest(1, "plaza-fence")),
            game.sent.filter {
                it is Action.FinishRequest
            },
        )
        assertEquals("Request done: Rudy paid ₱450.", world.ui.toast?.message)
        assertEquals(ToastType.Positive, world.ui.toast?.type)
        assertEquals(cash + 450, player.cash)
        val fx = assertNotNull(world.ui.feedback?.fx)
        assertEquals("FX/Hammer", fx.sprite)
        assertEquals(Tile(5, 1), fx.tile)
        assertTrue(world.ui.feedback!!.floats.isNotEmpty())
        assertTrue(engine.requests.none { it.id == 1 })
    }

    @Test
    fun noRequestAtASpotMeansNothingInReach() = runTest {
        board()
        val world = world()
        world.onAction(WorldAction.Moved(Tile(5, 1)))
        assertNull(world.ui.inReach?.interactable?.fixSpot)
        assertTrue(world.ui.fixSpots.isEmpty())
    }

    @Test
    fun aTooTiredFixToastsTheReasonAndSendsNothing() = runTest {
        board(fix(1, takenBy = player.id))
        human { it.copy(stamina = 3) }
        val world = world()
        world.onAction(WorldAction.Moved(Tile(5, 1)))
        assertEquals("Too tired", world.ui.inReach?.blocked?.label, "${world.ui.inReach} ${player.stamina}")
        world.onAction(WorldAction.Use)
        assertTrue(game.sent.none { it is Action.FinishRequest })
        assertEquals(ToastType.Warning, world.ui.toast?.type)
    }

    @Test
    fun theDecalsStandOnlyWhileAFixIsOnTheBoard() = runTest {
        board(fix(1, takenBy = player.id), fix(2, "market-roof", "pilar"))
        val world = world()
        assertEquals(setOf("plaza-fence", "market-roof"), world.ui.fixSpots)
        val map = assertNotNull(world.ui.map)
        val has = { name: String -> name == "Prop/Broken fence" || name == "Prop/Broken roof" }
        val decals = fixDecals(map, world.ui.fixSpots, has)
        assertEquals(setOf("Prop/Broken fence", "Prop/Broken roof"), decals.map { it.sprite }.toSet())
        assertEquals(setOf(80, 112), decals.map { it.rect.x }.toSet())

        // A sprite the atlas lacks draws nothing (no placeholder box).
        assertTrue(fixDecals(map, world.ui.fixSpots) { false }.isEmpty())

        fake.act(Action.FinishRequest(1, "plaza-fence"))
        assertEquals(setOf("market-roof"), world.ui.fixSpots)
        assertEquals(listOf("Prop/Broken roof"), fixDecals(map, world.ui.fixSpots, has).map { it.sprite })
        board()
        assertTrue(fixDecals(map, world.ui.fixSpots, has).isEmpty())
    }

    @Test
    fun theMapAppMarksOnlySpotsYouTook() = runTest {
        board(fix(1, takenBy = player.id), fix(2, "market-roof", "pilar"))
        val world = world()
        world.onAction(WorldAction.OpenPhone)
        world.onAction(WorldAction.OpenPhoneApp(PhoneApp.Map))
        val map = (world.ui.phone as PhoneSheet.MapApp).map
        assertEquals(listOf(PixelPoint(88, 24)), map.fixMarks)
        board(fix(2, "market-roof", "pilar"))
        assertTrue((world.ui.phone as PhoneSheet.MapApp).map.fixMarks.isEmpty())
    }

    @Test
    fun minutesReadHoursAndMinutes() {
        assertEquals("1 h", minutesLabel(60))
        assertEquals("45 min", minutesLabel(45))
        assertEquals("1 h 30 min", minutesLabel(90))
    }
}
