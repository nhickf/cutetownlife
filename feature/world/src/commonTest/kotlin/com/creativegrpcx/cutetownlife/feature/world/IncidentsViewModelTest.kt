package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.CollisionGrid
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.DramaTunables
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Request
import com.creativegrpcx.cutetownlife.core.sim.RequestKind
import com.creativegrpcx.cutetownlife.core.sim.Sickness
import com.creativegrpcx.cutetownlife.core.sim.Theft
import com.creativegrpcx.cutetownlife.core.sim.Upgrade
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.healerFee
import com.creativegrpcx.cutetownlife.core.sim.netWorth
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.ui.FEELING_BETTER
import com.creativegrpcx.cutetownlife.core.ui.THEFT_PREVENTION
import com.creativegrpcx.cutetownlife.core.ui.dayLabel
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
 * Incidents on screen (CTL-960, D-1404): the morning card's theft and cold lines, the Sick chip and its card, the
 * door lock at the Hardware Store, lost things on the board and the Search button, on the real engine.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class IncidentsViewModelTest {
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

    private fun drama(change: (DramaTunables) -> DramaTunables) = fake.update {
        it.copy(tunables = it.tunables.copy(drama = change(it.tunables.drama)))
    }

    private fun card() = MorningCard("Dry 3 · Wed", WeatherIcon.Clear, "Clear", listOf("Chore line", "Other line"))

    // ---- The morning card ----

    @Test
    fun theftLinesComeBeforeTheColdAndTheRest() {
        val drama = DramaTunables()
        val theft = Theft(ItemIds.TOMATO, 4, fromChest = true)
        val both = card().withIncidents(theft, Sickness(since = 3, until = 4), drama)
        assertEquals(MORNING_LINES, both.today.size)
        assertEquals("Overnight: 4 kg tomato went missing from your chest.", both.today[0])
        assertEquals(THEFT_PREVENTION, both.today[1])
        assertTrue(both.today[2].startsWith("You caught a cold. −20 max stamina until Dry 4"), both.today[2])

        val cold = card().withIncidents(null, Sickness(since = 3, until = 4), drama)
        assertTrue(cold.today.first().startsWith("You caught a cold"))
        assertEquals("Chore line", cold.today[1])
        assertEquals(card(), card().withIncidents(null, null, drama))
    }

    @Test
    fun aNightsTheftIsTheMorningCardsFirstLines() = runTest {
        val world = world()
        drama { it.copy(theftChancePercent = 100, sickChancePercent = 0, sickSkippedMealsPercent = 0) }
        human {
            it.copy(joinedDay = -20, inventory = it.inventory.add(ItemIds.TOMATO, 10, engine.date))
        }
        fake.act(Action.Sleep)
        world.onAction(WorldAction.DismissNight)
        val morning = assertNotNull(world.ui.morning)
        // The stray's line (a veteran of 20 days) is first of all; the theft follows it.
        val at = morning.today.indexOfFirst { it.startsWith("Overnight: ") }
        assertTrue(at >= 0, morning.today.toString())
        assertEquals(THEFT_PREVENTION, morning.today[at + 1])
    }

    @Test
    fun aNightsColdIsTheMorningCardsFirstLineAndTheChipShows() = runTest {
        val world = world()
        drama { it.copy(theftChancePercent = 0, sickChancePercent = 0, sickSkippedMealsPercent = 100) }
        human { it.copy(joinedDay = -20) }
        fake.act(Action.Sleep)
        world.onAction(WorldAction.DismissNight)
        val morning = assertNotNull(world.ui.morning)
        assertTrue(morning.today.any { it.startsWith("You caught a cold.") }, morning.today.toString())
        val sick = assertNotNull(player.sick)
        assertEquals("06:00 ${GameDate(sick.until + 1).dayLabel}", world.ui.hud?.sickUntil)
    }

    // ---- The Sick chip and its card ----

    private fun makeSick(cash: Long = 5_000) =
        human { it.copy(cash = cash, sick = Sickness(since = 1, until = 2), stamina = 40) }

    @Test
    fun theChipSaysUntilWhenAndNothingWhenWell() = runTest {
        val world = world()
        assertNull(world.ui.hud?.sickUntil)
        makeSick()
        assertEquals("06:00 Dry 3", world.ui.hud?.sickUntil)
        assertNull(world.ui.sickCard)
    }

    @Test
    fun theChipOpensTheCardWhichHoldsWalkingAndBackCloses() = runTest {
        makeSick()
        val world = world()
        world.onAction(WorldAction.OpenSickCard)
        val card = assertNotNull(world.ui.sickCard)
        val fee = engine.tunables.healerFee(engine.netWorth(player.id))
        assertEquals("See the healer · ${pesos(fee)}", card.button)
        assertNull(card.blocked)
        assertTrue(card.lines.single().startsWith("You caught a cold. −"), card.lines.toString())
        assertTrue(world.ui.holdsWalking)

        world.onAction(WorldAction.Back)
        assertNull(world.ui.sickCard)
        assertFalse(world.ui.holdsWalking)

        world.onAction(WorldAction.OpenSickCard)
        world.onAction(WorldAction.CloseSickCard)
        assertNull(world.ui.sickCard)
        assertTrue(game.sent.none { it is Action.TreatSickness })
    }

    @Test
    fun theChipDoesNothingWhenWell() = runTest {
        val world = world()
        world.onAction(WorldAction.OpenSickCard)
        assertNull(world.ui.sickCard)
    }

    @Test
    fun seeingTheHealerCuresClosesTheCardAndToasts() = runTest {
        makeSick()
        val world = world()
        world.onAction(WorldAction.OpenSickCard)
        val fee = engine.tunables.healerFee(engine.netWorth(player.id))
        val cash = player.cash
        val clock = player.clock.minutes

        world.onAction(WorldAction.TreatSickness)

        assertEquals(listOf<Action>(Action.TreatSickness), game.sent.filterIsInstance<Action.TreatSickness>())
        assertNull(player.sick)
        assertEquals(cash - fee, player.cash)
        assertEquals(clock + engine.tunables.drama.sickTreatMinutes, player.clock.minutes)
        assertNull(world.ui.sickCard)
        assertNull(world.ui.hud?.sickUntil)
        assertEquals(FEELING_BETTER, world.ui.toast?.message)
        assertEquals(ToastType.Positive, world.ui.toast?.type)
    }

    @Test
    fun withoutCashTheButtonIsDisabledWithWhyAndSendsNothing() = runTest {
        makeSick(cash = 0)
        val world = world()
        world.onAction(WorldAction.OpenSickCard)
        assertEquals("Not enough cash", world.ui.sickCard?.blocked)

        world.onAction(WorldAction.TreatSickness)

        assertTrue(game.sent.none { it is Action.TreatSickness })
        assertNotNull(player.sick)
        assertNotNull(world.ui.sickCard, "the card stays")
        assertEquals("Not enough cash", world.ui.toast?.message)
        assertEquals(ToastType.Warning, world.ui.toast?.type)
    }

    @Test
    fun tooLateInTheDayIsTooLate() = runTest {
        makeSick()
        human { it.copy(clock = Clock.at(1, 45)) }
        val world = world()
        world.onAction(WorldAction.OpenSickCard)
        assertEquals("Too late", world.ui.sickCard?.blocked)
    }

    // ---- The door lock ----

    @Test
    fun theDoorLockIsARowOnTheToolsTabUntilOwned() = runTest {
        human { it.copy(cash = 5_000) }
        world()
        val row = engine.storeSheet(player, StoreTab.Tools).rows.single { it.item == StoreItem.Buy(Upgrade.DOOR_LOCK) }
        assertEquals("Door lock", row.name)
        assertEquals(pesos(engine.tunables.drama.doorLockPrice), row.price)
        assertEquals("Buy", row.action)

        fake.act(Action.Wait((8 - 5) * 60))
        assertTrue(fake.act(Action.BuyUpgrade(Upgrade.DOOR_LOCK))!!.accepted)
        assertTrue(player.doorLock)
        val owned = engine.storeSheet(player, StoreTab.Tools).rows.single { it.item == row.item }
        assertEquals("Owned", owned.action)
    }

    @Test
    fun buyingTheLockThroughTheStoreSheet() = runTest {
        human { it.copy(cash = 5_000) }
        val world = world()
        fake.act(Action.Wait((8 - 5) * 60))
        world.onAction(WorldAction.Moved(Tile(4, 0)))
        world.onAction(WorldAction.Use)
        world.onAction(WorldAction.Shop)
        world.onAction(WorldAction.BuyAtStore(StoreItem.Buy(Upgrade.DOOR_LOCK)))
        assertTrue(player.doorLock)
        assertEquals(
            "Owned",
            world.ui.store?.rows?.single { it.item == StoreItem.Buy(Upgrade.DOOR_LOCK) }?.action,
        )
    }

    // ---- Lost things ----

    private fun find(
        id: Int,
        place: String = "Your farm",
        who: String = "mika",
        thing: String = "camera",
        takenBy: String? = null,
        pay: Long = 300,
    ) = Request(
        id = id,
        kind = RequestKind.FIND,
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

    private fun WorldViewModel.searchTile(place: String = "Your farm"): Tile {
        val map = checkNotNull(ui.map)
        return checkNotNull(NeighbourPlaces(map, CollisionGrid.of(map)).placeTile(place))
    }

    @Test
    fun aFindCardNamesTheThingThePlaceTheCostAndThePay() = runTest {
        board(find(1, place = "River"), find(2, place = "Plaza", who = "pilar", thing = "keys"))
        val card = engine.requestsView(player).open.first()
        assertEquals("Mika", card.name)
        assertEquals("Find the camera", card.title)
        assertEquals("30 min · 5 stamina", card.have)
        assertEquals("Mika lost her camera by the river.", card.where)
        assertEquals("₱300", card.pay)
        assertTrue(card.find)
        assertFalse(card.fix)
        assertFalse(card.ready)
        assertTrue(card.canTake)
        assertEquals("Find the keys", engine.requestsView(player).open.last().title)
        assertEquals(setOf("mika", "pilar"), engine.requestMarks(player))
    }

    @Test
    fun takingAFindMovesItsCardToMine() = runTest {
        board(find(1))
        val world = world()
        world.onAction(WorldAction.Moved(Tile(16, 1)))
        world.onAction(WorldAction.Use)
        world.onAction(WorldAction.ChooseJobsTab(JobsTab.Requests))
        world.onAction(WorldAction.TakeRequest(1))
        assertEquals("Find the camera", world.ui.jobs?.requests?.mine?.single()?.title)
    }

    @Test
    fun theSearchVerbSaysWhyNotUntilTheFindIsYours() = runTest {
        board(find(1), find(2, place = "Plaza", who = "pilar", takenBy = "someone"))
        val open = engine.findVerb(player, "Your farm")
        assertEquals(Verb.Search, open.verb)
        assertEquals("Not taken", open.blocked?.label)
        assertEquals("Taken", engine.findVerb(player, "Plaza").blocked?.label)
        assertEquals("Not taken", engine.findVerb(player, "River").blocked?.label, "nothing lost there")

        board(find(1, takenBy = player.id))
        val mine = engine.findVerb(player, "Your farm")
        assertNull(mine.blocked)
        assertEquals("30 min · 5 stamina", mine.cost)
        human { it.copy(stamina = 4) }
        assertEquals("Too tired", engine.findVerb(player, "Your farm").blocked?.label)
        human { it.copy(stamina = 100, clock = Clock.at(1, 45)) }
        assertEquals("Too late", engine.findVerb(player, "Your farm").blocked?.label)
    }

    @Test
    fun theSearchSpotIsOnTheVillageWhileAFindIsOnTheBoardAndSearchSendsFinishRequest() = runTest {
        board(find(1, takenBy = player.id))
        val world = world()
        val tile = world.searchTile()
        world.onAction(WorldAction.Moved(tile))
        val reach = assertNotNull(world.ui.inReach)
        assertEquals(Verb.Search, reach.verb)
        assertNull(reach.blocked)
        val cash = player.cash

        world.onAction(WorldAction.Use)

        assertEquals(
            listOf<Action>(Action.FinishRequest(1, "Your farm")),
            game.sent.filterIsInstance<Action.FinishRequest>(),
        )
        assertEquals("Found it! Mika paid ₱300.", world.ui.toast?.message)
        assertEquals(ToastType.Positive, world.ui.toast?.type)
        assertEquals(cash + 300, player.cash)
        assertEquals("FX/Sparkle", world.ui.feedback?.fx?.sprite)
        assertEquals(tile, world.ui.feedback?.fx?.tile)
        assertTrue(world.ui.feedback!!.floats.isNotEmpty())
        assertTrue(engine.requests.none { it.id == 1 })
    }

    @Test
    fun anOpenFindsSpotSaysNotTakenAndNoFindMeansNoSpot() = runTest {
        board(find(1))
        val world = world()
        val tile = world.searchTile()
        world.onAction(WorldAction.Moved(tile))
        assertEquals(Verb.Search, world.ui.inReach?.verb)
        assertEquals("Not taken", world.ui.inReach?.blocked?.label)
        world.onAction(WorldAction.Use)
        assertTrue(game.sent.none { it is Action.FinishRequest })
        assertEquals(ToastType.Warning, world.ui.toast?.type)

        board()
        world.onAction(WorldAction.Moved(Tile(1, 2)))
        world.onAction(WorldAction.Moved(tile))
        assertTrue(world.ui.inReach?.verb != Verb.Search)
    }

    @Test
    fun aTooTiredSearchToastsTheReasonAndSendsNothing() = runTest {
        board(find(1, takenBy = player.id))
        human { it.copy(stamina = 2) }
        val world = world()
        world.onAction(WorldAction.Moved(world.searchTile()))
        assertEquals("Too tired", world.ui.inReach?.blocked?.label)
        world.onAction(WorldAction.Use)
        assertTrue(game.sent.none { it is Action.FinishRequest })
        assertEquals(ToastType.Warning, world.ui.toast?.type)
    }

    @Test
    fun theMapAppMarksTheSpotOfAFindYouTook() = runTest {
        board(find(1, takenBy = player.id), find(2, place = "Plaza", who = "pilar"))
        val world = world()
        val tile = world.searchTile()
        val village = checkNotNull(world.ui.map)
        world.onAction(WorldAction.OpenPhone)
        world.onAction(WorldAction.OpenPhoneApp(PhoneApp.Map))
        val marks = (world.ui.phone as PhoneSheet.MapApp).map.fixMarks
        val rect = village.rectOf(tile)
        assertEquals(
            listOf(
                com.creativegrpcx.cutetownlife.core.render.PixelPoint(
                    rect.x + rect.w / 2,
                    rect.y + rect.h / 2,
                ),
            ),
            marks,
        )
    }
}
