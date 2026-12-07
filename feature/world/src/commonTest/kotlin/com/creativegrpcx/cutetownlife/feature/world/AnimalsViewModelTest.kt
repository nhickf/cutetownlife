package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.data.NewGame
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Animal
import com.creativegrpcx.cutetownlife.core.sim.AnimalKind
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Role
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

/** The cooperative's animal counter, the coop and the pen through the world screen, on the real engine (CTL-808). */
@OptIn(ExperimentalCoroutinesApi::class)
class AnimalsViewModelTest {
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
    fun aNewButcher() = runTest { fake.newGame(1, NewGame(role = Role.BUTCHER)) }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val player get() = fake.game.value!!.player

    private fun human(change: (Player) -> Player) {
        fake.update { s -> s.copy(players = s.players.map { if (it.human) change(it) else it }) }
    }

    private suspend fun at(clock: Clock) {
        game.act(Action.Wait(clock.minutes - player.clock.minutes))
        game.sent.clear()
    }

    /** Into the cooperative, talk to Carmen, Shop: the counter's sheet, on its Animals tab. */
    private fun WorldViewModel.openCounter(): CoopSheet {
        onAction(WorldAction.Moved(COOP_DOOR))
        assertEquals("cooperative", ui.map?.id)
        onAction(WorldAction.Use)
        onAction(WorldAction.Shop)
        return assertNotNull(ui.coop)
    }

    private fun WorldViewModel.standAt(tile: Tile) {
        onAction(WorldAction.Moved(tile))
        assertEquals("village-v1", ui.map?.id)
    }

    private fun hens(count: Int) = List(count) { Animal(it + 1, AnimalKind.CHICKEN, fedDays = 7) }

    @Test
    fun buyingAChickWithoutThePermitShowsThePermitRefusal() = runTest {
        at(Clock.at(9, 0))
        human { it.copy(livestockPermit = false) }
        val world = world()
        val sheet = world.openCounter()
        assertEquals(CoopTab.Animals, sheet.tab)
        val permit = assertNotNull(sheet.animals.permit)
        assertEquals("Livestock permit", permit.title)
        assertEquals("₱2,500", permit.price)
        assertFalse(permit.held)

        world.onAction(WorldAction.BuyAnimal(AnimalKind.CHICKEN))

        assertEquals(listOf<Action>(Action.Talk("carmen"), Action.BuyAnimal(AnimalKind.CHICKEN)), game.sent)
        assertEquals("You need the livestock permit first.", world.ui.toast?.message)
        assertEquals(ToastType.Warning, world.ui.toast?.type)
        assertEquals(2, player.animals.size, "nothing was bought")
        assertEquals(9_000, player.cash)

        // Buying the permit shows it held, with the renewal.
        world.onAction(WorldAction.BuyLivestockPermit)
        assertTrue(player.livestockPermit)
        assertEquals(6_500, player.cash)
        assertEquals("Bought the livestock permit for ₱2,500.", world.ui.toast?.message)
        val held = assertNotNull(world.ui.coop?.animals?.permit)
        assertEquals("Livestock permit · held", held.title)
        assertEquals("Renews for ₱250 each season", held.note)
    }

    @Test
    fun aFarmerSeesButchersKeepAnimalsAndNoRows() = runTest {
        fake.newGame(1, NewGame(role = Role.FARMER))
        at(Clock.at(9, 0))
        val world = world()
        val sheet = world.openCounter()

        assertEquals(CoopTab.Animals, sheet.tab)
        assertEquals("Butchers keep animals", sheet.animals.note)
        assertFalse(sheet.animals.butcher)
        assertNull(sheet.animals.permit)
        assertTrue(sheet.animals.animals.isEmpty())

        // Feed and bait are for any role.
        world.onAction(WorldAction.ChooseCoopTab(CoopTab.Feed))
        val feed = assertNotNull(world.ui.coop?.feed)
        assertNull(feed.discount, "only the butcher's price is cut")
        world.onAction(WorldAction.SetQuantity(4))
        assertEquals("₱100", world.ui.coop?.feed?.total)

        // A farmer at the coop: Feed all says it's not theirs, and a tap on the coop doesn't open a sheet.
        world.onAction(WorldAction.CloseSheet)
        world.onAction(WorldAction.Bumped(ROOM_DOOR))
        world.standAt(COOP_SPOT)
        val reach = assertNotNull(world.ui.inReach)
        assertEquals(Verb.FeedAll, reach.verb)
        assertEquals("Not yours", reach.blocked?.label)
        assertEquals("Butchers keep animals.", reach.blocked?.detail)
        world.onAction(WorldAction.OpenAnimals(AnimalPlace.Coop))
        assertNull(world.ui.animals)
        assertEquals("Butchers keep animals.", world.ui.toast?.message)
        assertTrue(game.sent.none { it == Action.FeedAnimals })
    }

    @Test
    fun feedAllSendsFeedAnimalsAndShowsTheFeedLeft() = runTest {
        human { it.copy(feedGrams = 3_400) }
        val world = world()
        world.standAt(COOP_SPOT)
        val reach = assertNotNull(world.ui.inReach)
        assertEquals(Verb.FeedAll, reach.verb)
        assertEquals("15 min · 5 stamina", reach.cost)
        assertNull(reach.blocked)

        world.onAction(WorldAction.Use)

        assertEquals(listOf<Action>(Action.FeedAnimals), game.sent)
        assertTrue(player.animals.all { it.fedToday })
        assertEquals(3_000, player.feedGrams)
        assertEquals("Fed 2 animals. Feed left: 3 kg.", world.ui.toast?.message)
        assertEquals(ToastType.Positive, world.ui.toast?.type)
        assertEquals("Fed", world.ui.inReach?.blocked?.label)
        assertEquals("Everyone is fed today.", world.ui.inReach?.blocked?.detail)

        // The sheet refreshes: fed today, the feed held.
        world.onAction(WorldAction.OpenAnimals(AnimalPlace.Coop))
        val sheet = assertNotNull(world.ui.animals)
        assertTrue(sheet.rows.all { it.fed && it.fedLine == "Fed today" })
        assertEquals("Feed 3 kg · corn 0 kg", sheet.feedHeld)
        assertEquals("Fed", sheet.feedAllBlocked?.label)
    }

    @Test
    fun theSheetListsEachHenAndFeedAllFromItFeeds() = runTest {
        human { it.copy(feedGrams = 3_400, animals = it.animals + Animal(3, AnimalKind.CHICKEN)) }
        val world = world()
        world.standAt(COOP_SPOT)
        world.onAction(WorldAction.OpenAnimals(AnimalPlace.Coop))
        val sheet = assertNotNull(world.ui.animals)

        assertEquals("Coop", sheet.title)
        assertEquals(listOf("Hen 1", "Hen 2", "Chick 3"), sheet.rows.map { it.name })
        assertEquals("Lays an egg each fed day", sheet.rows[0].age)
        assertEquals("0 of 7 fed days", sheet.rows[2].age)
        assertEquals("Not fed yet", sheet.rows[0].fedLine)
        assertEquals("♥♥♥♡♡", sheet.rows[0].heartsText, "happiness 50 is three hearts")
        assertEquals("Coop needs 0.6 kg a day", sheet.needs)
        assertEquals("Feed 3.4 kg · corn 0 kg", sheet.feedHeld)
        assertEquals("Eggs come in overnight", sheet.note)
        assertEquals("15 min · 5 stamina", sheet.feedAllCost)
        assertNull(sheet.feedAllBlocked)

        world.onAction(WorldAction.FeedAll)

        assertEquals(listOf<Action>(Action.FeedAnimals), game.sent)
        assertEquals("Fed 3 animals. Feed left: 2.8 kg.", world.ui.toast?.message)
        assertEquals("Feed 2.8 kg · corn 0 kg", world.ui.animals?.feedHeld)
        assertTrue(world.ui.animals?.rows?.all { it.fed } == true)
    }

    @Test
    fun theEmptyPenSaysWhereToGetPigs() = runTest {
        val world = world()
        world.standAt(PEN_SPOT)
        assertEquals(Verb.FeedAll, world.ui.inReach?.verb)
        // One button feeds the coop and the pen together: the hens still need feed.
        assertEquals("Not enough feed", world.ui.inReach?.blocked?.label)
        world.onAction(WorldAction.OpenAnimals(AnimalPlace.Pen))
        val sheet = assertNotNull(world.ui.animals)
        assertEquals("Pen", sheet.title)
        assertTrue(sheet.rows.isEmpty())
        assertEquals("No pigs yet: Carmen sells piglets from Livestock 2.", sheet.empty)
        assertNull(sheet.note)
    }

    @Test
    fun feedAllIsDisabledWithoutAnimalsOrWithoutFeed() = runTest {
        val world = world()
        world.standAt(COOP_SPOT)
        // Two hens eat 0.4 kg; the bag holds no feed or corn.
        val short = assertNotNull(world.ui.inReach?.blocked)
        assertEquals("Not enough feed", short.label)
        assertEquals("Feed all needs 0.4 kg; you have 0 kg of feed and corn.", short.detail)
        world.onAction(WorldAction.Use)
        assertEquals(short.detail, world.ui.toast?.message)
        assertEquals(ToastType.Warning, world.ui.toast?.type)
        assertTrue(game.sent.isEmpty(), "the screen doesn't send what it knows the engine refuses")

        // Corn feeds like 2 kg of feed (CTL-881): 1 kg of corn covers 0.4 kg.
        human { it.copy(inventory = it.inventory.add(ItemIds.CORN, 1, on = fake.game.value!!.state.date)) }
        assertNull(world.ui.inReach?.blocked)

        human { it.copy(animals = emptyList()) }
        assertEquals("Nothing to feed", world.ui.inReach?.blocked?.label)
        assertEquals("No animals to feed.", world.ui.inReach?.blocked?.detail)
    }

    @Test
    fun buyingAChickAddsItAndTheRoomUpdates() = runTest {
        at(Clock.at(9, 0))
        val world = world()
        val sheet = world.openCounter()
        val rows = sheet.animals.animals
        assertEquals(listOf("Chick", "Piglet"), rows.map { it.name })
        assertEquals("₱120", rows[0].price, "the engine charges chicks as listed")
        assertEquals("Coop 2 of 8", rows[0].room, "a new butcher has 2 hens")
        assertEquals("₱1,000", rows[1].price)
        assertEquals("Pen 0 of 4", rows[1].room)
        assertEquals("Needs Livestock 2", rows[1].needs)
        assertEquals("Livestock permit · held", sheet.animals.permit?.title, "a butcher starts with the permit")

        world.onAction(WorldAction.BuyAnimal(AnimalKind.CHICKEN))

        assertEquals(listOf<Action>(Action.Talk("carmen"), Action.BuyAnimal(AnimalKind.CHICKEN)), game.sent)
        assertEquals(3, player.animals.size)
        assertEquals(9_000 - 120L, player.cash)
        assertEquals("Bought a chick for ₱120.", world.ui.toast?.message)
        assertEquals(ToastType.Positive, world.ui.toast?.type)
        assertEquals("Coop 3 of 8", world.ui.coop?.animals?.animals?.first()?.room)

        world.onAction(WorldAction.BuyAnimal(AnimalKind.PIG))
        assertEquals("That needs Livestock 2.", world.ui.toast?.message)
        assertEquals(ToastType.Warning, world.ui.toast?.type)
    }

    @Test
    fun aFullCoopRefusesWithTheRoom() = runTest {
        at(Clock.at(9, 0))
        human { it.copy(animals = hens(8)) }
        val world = world()
        val sheet = world.openCounter()
        assertEquals("Coop 8 of 8", sheet.animals.animals.first().room)

        world.onAction(WorldAction.BuyAnimal(AnimalKind.CHICKEN))

        assertEquals(listOf<Action>(Action.Talk("carmen"), Action.BuyAnimal(AnimalKind.CHICKEN)), game.sent)
        assertEquals("The coop is full: 8 of 8.", world.ui.toast?.message)
        assertEquals(ToastType.Warning, world.ui.toast?.type)
        assertEquals(8, player.animals.size)
        assertEquals(9_000, player.cash)
    }

    @Test
    fun feedIsBoughtAtTheButchersPrice() = runTest {
        at(Clock.at(9, 0))
        val world = world()
        world.openCounter()
        world.onAction(WorldAction.ChooseCoopTab(CoopTab.Feed))
        val feed = assertNotNull(world.ui.coop?.feed)
        assertEquals("Feed ₱25 a kg", feed.price)
        assertEquals("Butcher's price: 15% off", feed.discount)
        assertEquals("Have 0 kg of feed", feed.has)
        assertEquals("1 kg of corn feeds like 2 kg of feed", feed.corn)
        assertEquals(1, feed.quantity)

        world.onAction(WorldAction.SetQuantity(5))
        assertEquals("₱106", world.ui.coop?.feed?.total)
        world.onAction(WorldAction.BuyFeed)

        assertEquals(listOf<Action>(Action.Talk("carmen"), Action.BuyFeed(5)), game.sent)
        assertEquals(5_000, player.feedGrams)
        assertEquals(9_000 - 106L, player.cash)
        assertEquals("Bought 5 kg of feed for ₱106.", world.ui.toast?.message)
        assertEquals(ToastType.Positive, world.ui.toast?.type)
        assertEquals("Have 5 kg of feed", world.ui.coop?.feed?.has)
        assertEquals(1, world.ui.coop?.feed?.quantity, "the quantity resets after a purchase")

        // A tab change resets the quantity too.
        world.onAction(WorldAction.SetQuantity(3))
        world.onAction(WorldAction.ChooseCoopTab(CoopTab.Bait))
        assertEquals(1, world.ui.coop?.bait?.quantity)
    }

    @Test
    fun theMorningCardNamesTheEggsTheHensLaid() = runTest {
        human { it.copy(feedGrams = 1_000) }
        val world = world()
        game.act(Action.FeedAnimals)
        game.act(Action.Sleep)

        assertEquals("Your hens laid 2 eggs", world.ui.morning?.today?.first())
        assertTrue((world.ui.morning?.today?.size ?: 0) <= MORNING_LINES)
    }

    @Test
    fun unfedHensLayNothingSoThereIsNoEggLine() = runTest {
        val world = world()
        game.act(Action.Sleep)

        assertNotNull(world.ui.morning)
        assertTrue(world.ui.morning?.today.orEmpty().none { it.startsWith("Your hens") })
    }

    @Test
    fun oneEggIsSingular() {
        val card = MorningCard("Dry 1 · Mon", WeatherIcon.Clear, "Clear", listOf("A payday"))
        assertEquals(listOf("Your hens laid 1 egg", "A payday"), card.withEggs(1).today)
        assertEquals(card, card.withEggs(0))
    }

    private companion object {
        val COOP_DOOR = Tile(9, 0)
        val ROOM_DOOR = Tile(2, 5)
        val COOP_SPOT = Tile(10, 4)
        val PEN_SPOT = Tile(14, 1)
    }
}
