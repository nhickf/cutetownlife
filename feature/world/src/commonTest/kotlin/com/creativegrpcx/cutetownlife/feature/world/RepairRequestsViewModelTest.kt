package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.CollisionGrid
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Balance
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Request
import com.creativegrpcx.cutetownlife.core.sim.RequestKind
import com.creativegrpcx.cutetownlife.core.sim.Skill
import com.creativegrpcx.cutetownlife.core.sim.TradesCourse
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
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

/**
 * Repair requests on screen (CTL-1020): the board's REPAIR cards, the Repair button at the place and its disabled
 * reasons, the finish, and the Map app's mark, on the real engine.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RepairRequestsViewModelTest {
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

    private fun human(change: (Player) -> Player) = fake.update { s ->
        s.copy(players = s.players.map { if (it.human) change(it) else it })
    }

    /** Certified, at Trades [level], with [parts] spare parts in the bag, rested and early. */
    private fun tradesperson(level: Int = 1, parts: Long = 2) = human {
        val xp = Balance.XP_FOR_LEVEL.getOrElse(level - 1) { 0L }
        it.copy(
            trades = TradesCourse(enrolledOn = 1, classesDone = 3, lastClassOn = 1, certifiedOn = 1),
            skillMilliXp = it.skillMilliXp + (Skill.TRADES to xp * 1_000),
            inventory = if (parts > 0) it.inventory.add(ItemIds.SPARE_PARTS, parts, engine.date) else it.inventory,
            stamina = 100,
            clock = Clock.at(9, 0),
        )
    }

    private fun repair(
        id: Int,
        place: String = "Your farm",
        who: String = "rosa",
        thing: String = "water_pump",
        takenBy: String? = null,
        pay: Long = 520,
    ) = Request(
        id = id,
        kind = RequestKind.REPAIR,
        requester = who,
        itemId = thing,
        count = 0,
        pay = pay,
        postedOn = engine.date.day,
        dueDay = engine.date.day + 3,
        takenBy = takenBy,
        place = place,
    )

    private fun board(vararg requests: Request) =
        fake.update { it.copy(requests = requests.toList(), nextRequestId = requests.size + 1) }

    private fun WorldViewModel.repairTile(place: String = "Your farm"): Tile {
        val map = checkNotNull(ui.map)
        return checkNotNull(NeighbourPlaces(map, CollisionGrid.of(map)).placeTile(place))
    }

    // ---- The board's cards ----

    @Test
    fun aRepairCardNamesTheThingThePlaceTheCostAndThePay() = runTest {
        board(repair(1, place = "Plaza"))
        val card = engine.requestsView(player).open.single()
        assertEquals("Rosa", card.name)
        assertEquals("Fix Rosa's water pump", card.title)
        assertEquals("At the plaza · 1 h · 10 stamina · 1 spare part · Trades 2", card.have)
        assertEquals("₱520", card.pay)
        assertTrue(card.repair)
        assertFalse(card.fix)
        assertFalse(card.find)
        assertFalse(card.ready)
        assertTrue(card.canTake, "taking is free, certified or not")
        assertEquals("Needs the Trades course", card.note)
    }

    @Test
    fun aCertifiedPlayersCardHasNoNote() = runTest {
        tradesperson()
        board(repair(1, place = "Market", thing = "radio"))
        val card = engine.requestsView(player).open.single()
        assertNull(card.note)
        assertEquals("At the market · 1 h · 10 stamina · 1 spare part · Trades 1", card.have)
    }

    @Test
    fun takingARepairWithoutTheCourseMovesItsCardToMine() = runTest {
        board(repair(1))
        val world = world()
        world.onAction(WorldAction.Moved(Tile(16, 1)))
        world.onAction(WorldAction.Use)
        world.onAction(WorldAction.ChooseJobsTab(JobsTab.Requests))
        assertEquals("Fix Rosa's water pump", world.ui.jobs?.requests?.open?.single()?.title)
        world.onAction(WorldAction.TakeRequest(1))
        val mine = world.ui.jobs?.requests?.mine?.single()
        assertEquals("Fix Rosa's water pump", mine?.title)
        assertEquals("Needs the Trades course", mine?.note)
        assertEquals(player.id, engine.requests.single().takenBy)
    }

    // ---- The Repair button ----

    @Test
    fun theRepairVerbShowsOnlyWhereYouTookARepair() = runTest {
        board(repair(1), repair(2, place = "Plaza", thing = "radio", takenBy = "someone"))
        assertNull(engine.repairVerb(player, "Your farm"), "open: no spot")
        assertNull(engine.repairVerb(player, "Plaza"), "someone else's: no spot")
        assertTrue(engine.repairPlaces(player).isEmpty())

        board(repair(1, takenBy = player.id))
        assertEquals(listOf("Your farm"), engine.repairPlaces(player))
        assertEquals(Verb.Repair, engine.repairVerb(player, "Your farm")?.verb)
    }

    @Test
    fun theRepairVerbSaysWhyInTheEnginesOrder() = runTest {
        board(repair(1, takenBy = player.id))
        assertEquals("Not certified", engine.repairVerb(player, "Your farm")?.blocked?.label)

        tradesperson(level = 1, parts = 0)
        assertEquals("Trades 2", engine.repairVerb(player, "Your farm")?.blocked?.label)
        assertEquals("This repair needs Trades 2.", engine.repairVerb(player, "Your farm")?.blocked?.detail)

        tradesperson(level = 2, parts = 0)
        assertEquals("Needs a spare part", engine.repairVerb(player, "Your farm")?.blocked?.label)

        human { it.copy(inventory = it.inventory.add(ItemIds.SPARE_PARTS, 1, engine.date), stamina = 5) }
        assertEquals("Too tired", engine.repairVerb(player, "Your farm")?.blocked?.label)

        human { it.copy(stamina = 100, clock = Clock.at(1, 30)) }
        assertEquals("Too late", engine.repairVerb(player, "Your farm")?.blocked?.label)

        human { it.copy(clock = Clock.at(9, 0)) }
        val ready = assertNotNull(engine.repairVerb(player, "Your farm"))
        assertNull(ready.blocked)
        assertEquals("60 min · 10 stamina", ready.cost)
    }

    @Test
    fun repairAtTheSpotSendsFinishRequestAndToastsThePay() = runTest {
        tradesperson(level = 2)
        board(repair(1, takenBy = player.id))
        val world = world()
        val tile = world.repairTile()
        world.onAction(WorldAction.Moved(tile))
        val reach = assertNotNull(world.ui.inReach)
        assertEquals(Verb.Repair, reach.verb)
        assertNull(reach.blocked)
        val cash = player.cash
        val parts = player.inventory.count(ItemIds.SPARE_PARTS)
        val xp = player.skillMilliXp[Skill.TRADES] ?: 0L

        world.onAction(WorldAction.Use)

        assertEquals(
            listOf<Action>(Action.FinishRequest(1, "Your farm")),
            game.sent.filterIsInstance<Action.FinishRequest>(),
        )
        assertEquals("Request done: Rosa paid ₱520 · +30 Trades XP", world.ui.toast?.message)
        assertEquals(ToastType.Positive, world.ui.toast?.type)
        assertEquals(cash + 520, player.cash)
        assertEquals(parts - 1, player.inventory.count(ItemIds.SPARE_PARTS))
        assertEquals(xp + 30_000, player.skillMilliXp[Skill.TRADES])
        assertEquals("FX/Hammer", world.ui.feedback?.fx?.sprite)
        assertEquals(tile, world.ui.feedback?.fx?.tile)
        assertTrue(world.ui.feedback!!.floats.isNotEmpty())
        assertTrue(engine.requests.none { it.id == 1 })
    }

    @Test
    fun aBlockedRepairToastsTheReasonAndSendsNothing() = runTest {
        board(repair(1, takenBy = player.id))
        val world = world()
        world.onAction(WorldAction.Moved(world.repairTile()))
        assertEquals(Verb.Repair, world.ui.inReach?.verb)
        assertEquals("Not certified", world.ui.inReach?.blocked?.label)
        world.onAction(WorldAction.Use)
        assertTrue(game.sent.none { it is Action.FinishRequest })
        assertEquals(ToastType.Warning, world.ui.toast?.type)
    }

    @Test
    fun anOpenRepairHasNoSpot() = runTest {
        board(repair(1))
        val world = world()
        world.onAction(WorldAction.Moved(world.repairTile()))
        assertTrue(world.ui.inReach?.verb != Verb.Repair)
    }

    // ---- The Map app ----

    @Test
    fun theMapAppMarksTheRepairsYouTook() = runTest {
        board(repair(1, takenBy = player.id), repair(2, place = "Plaza", thing = "radio"))
        val world = world()
        val tile = world.repairTile()
        val village = checkNotNull(world.ui.map)
        world.onAction(WorldAction.OpenPhone)
        world.onAction(WorldAction.OpenPhoneApp(PhoneApp.Map))
        val rect = village.rectOf(tile)
        assertEquals(
            listOf(PixelPoint(rect.x + rect.w / 2, rect.y + rect.h / 2)),
            (world.ui.phone as PhoneSheet.MapApp).map.fixMarks,
        )
    }
}
