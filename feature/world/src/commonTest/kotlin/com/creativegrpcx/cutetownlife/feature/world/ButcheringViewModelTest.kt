package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.data.NewGame
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Animal
import com.creativegrpcx.cutetownlife.core.sim.AnimalKind
import com.creativegrpcx.cutetownlife.core.sim.EconomyEvent
import com.creativegrpcx.cutetownlife.core.sim.EconomyEventKind
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Tier
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.livePrice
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

/** Butchering, the live sale, swine fever and the night's animal lines through the world screen (CTL-809). */
@OptIn(ExperimentalCoroutinesApi::class)
class ButcheringViewModelTest {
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
    private val state get() = fake.game.value!!.state

    private fun human(change: (Player) -> Player) {
        fake.update { s -> s.copy(players = s.players.map { if (it.human) change(it) else it }) }
    }

    /** The pen in reach and its sheet open, with nothing sent yet. */
    private fun WorldViewModel.openPen(): AnimalsSheet {
        onAction(WorldAction.Moved(PEN_SPOT))
        assertEquals("village-v1", ui.map?.id)
        onAction(WorldAction.OpenAnimals(AnimalPlace.Pen))
        game.sent.clear()
        return assertNotNull(ui.animals)
    }

    /** Swine fever from today for 7 days (the last day is day 7), with the human among the affected. */
    private fun swineFever() {
        val day = state.date.day
        fake.update { s ->
            val me = s.players.first { it.human }.id
            s.copy(
                economyEvents = s.economyEvents + EconomyEvent(
                    EconomyEventKind.ANIMAL_DISEASE,
                    startDay = day,
                    days = 7,
                    strength = 40,
                    itemId = ItemIds.PORK,
                    affected = listOf(me),
                ),
            )
        }
    }

    @Test
    fun butcheringAddsPorkToTheBagAndSpendsTheTime() = runTest {
        human { it.copy(animals = it.animals + Animal(3, AnimalKind.PIG, fedDays = 21)) }
        val world = world()
        val sheet = world.openPen()
        val pig = sheet.rows.single()
        assertEquals("Pig 3", pig.name)
        assertEquals("Ready to butcher", pig.age)
        assertNull(pig.readyIn)
        val butcher = assertNotNull(pig.butcher)
        assertEquals("Butcher · 32 kg pork", butcher.label)
        assertEquals("30 min · 10 stamina", butcher.cost)
        assertNull(butcher.blocked)
        val clock = player.clock
        val stamina = player.stamina

        world.onAction(WorldAction.ButcherAnimal(3))

        assertEquals(listOf<Action>(Action.Butcher(3)), game.sent)
        assertEquals(32, player.inventory.count(ItemIds.PORK))
        assertEquals(clock.minutes + 30, player.clock.minutes)
        assertEquals(stamina - 10, player.stamina)
        assertTrue(player.animals.none { it.id == 3 })
        assertEquals("Butchered Pig 3: 32 kg of pork in your bag.", world.ui.toast?.message)
        assertEquals(ToastType.Positive, world.ui.toast?.type)
        assertTrue(world.ui.animals?.rows.orEmpty().isEmpty(), "the pig is gone from the pen")
    }

    @Test
    fun sellingLiveShowsTheEnginesPriceAndPaysIt() = runTest {
        human { it.copy(animals = it.animals + Animal(3, AnimalKind.PIG, fedDays = 21)) }
        val world = world()
        val price = state.livePrice(AnimalKind.PIG)
        assertTrue(price > 0)
        val sell = assertNotNull(world.openPen().rows.single().sellLive)
        assertEquals("Sell live · ${pesos(price)}", sell.label)
        assertEquals("5 min · 1 stamina", sell.cost)
        val cash = player.cash

        world.onAction(WorldAction.SellAnimalLive(3))

        assertEquals(listOf<Action>(Action.SellAnimal(3)), game.sent)
        assertEquals(cash + price, player.cash)
        assertTrue(player.animals.none { it.id == 3 })
        assertEquals("Sold Pig 3 live for ${pesos(price)}.", world.ui.toast?.message)
    }

    @Test
    fun aGrowingPigShowsTheFedDaysLeftAndNoDeals() = runTest {
        human { it.copy(animals = it.animals + Animal(3, AnimalKind.PIG, fedDays = 5)) }
        val world = world()
        val pig = world.openPen().rows.single()

        assertEquals("5 of 21 fed days", pig.age)
        assertEquals("Ready in 16 fed days", pig.readyIn)
        assertNull(pig.butcher)
        assertNull(pig.sellLive)

        // A pig one fed day short reads singular.
        human { it.copy(animals = it.animals.map { a -> if (a.id == 3) a.copy(fedDays = 20) else a }) }
        assertEquals("Ready in 1 fed day", world.ui.animals?.rows?.single()?.readyIn)

        // A tap with no button behind it sends nothing.
        world.onAction(WorldAction.ButcherAnimal(3))
        assertTrue(game.sent.isEmpty(), "no button, nothing sent")
    }

    @Test
    fun aTiredButcherSeesWhyButcheringIsOff() = runTest {
        human { it.copy(stamina = 5, animals = it.animals + Animal(3, AnimalKind.PIG, fedDays = 21)) }
        val world = world()
        val pig = world.openPen().rows.single()
        assertEquals("Too tired", pig.butcher?.blocked?.label)
        assertEquals("Butchering needs 10 stamina, you have 5.", pig.butcher?.blocked?.detail)
        assertNull(pig.sellLive?.blocked, "the live sale needs 1 stamina")

        world.onAction(WorldAction.ButcherAnimal(3))
        assertTrue(game.sent.isEmpty())
        assertEquals("Butchering needs 10 stamina, you have 5.", world.ui.toast?.message)
        assertEquals(ToastType.Warning, world.ui.toast?.type)
    }

    @Test
    fun swineFeverDisablesThePorkSaleWithTheDate() = runTest {
        human {
            it.copy(
                clock = Clock.at(6, 0),
                animals = it.animals + Animal(3, AnimalKind.PIG, fedDays = 21),
                inventory = it.inventory.add(ItemIds.PORK, 10, on = state.date),
            )
        }
        swineFever()
        val until = "Dry 8"
        val line = "Swine fever: no pork sales until $until."
        val world = world()
        val sheet = world.openPen()

        // The card: keep feeding, and the day sales come back.
        val card = assertNotNull(sheet.disease)
        assertEquals("Swine fever", card.title)
        assertEquals(listOf("Keep feeding: it still grows", "Not until $until"), card.lines)

        // The live sale is off with the date; butchering still works (the meat waits in the bag).
        val pig = sheet.rows.single()
        assertEquals("Not until $until", pig.sellLive?.blocked?.label)
        assertEquals(line, pig.sellLive?.blocked?.detail)
        assertNull(pig.butcher?.blocked)
        world.onAction(WorldAction.SellAnimalLive(3))
        assertTrue(game.sent.isEmpty(), "the screen doesn't send what the engine refuses")
        assertEquals(line, world.ui.toast?.message)
        assertEquals(ToastType.Warning, world.ui.toast?.type)

        // The wholesale and stall sheets' pork rows say the same.
        val market = state.marketSheet(player, MarketTab.Sell, null, null).rows.first { it.itemId == ItemIds.PORK }
        assertEquals(false, market.enabled)
        assertEquals(line, market.why)
        val stall = state.stallSheet(player, null, null, Tier.FAIR).goods.first { it.itemId == ItemIds.PORK }
        assertEquals(false, stall.enabled)
        assertEquals(line, stall.why)

        // The coop's meat isn't touched: no card there.
        assertNull(state.animalsSheet(player, AnimalPlace.Coop).disease)
    }

    @Test
    fun theNightSummaryListsEggsAndHungryAnimals() = runTest {
        // Two hens fed, a chick bought and never fed.
        human { it.copy(feedGrams = 1_000) }
        val world = world()
        game.act(Action.FeedAnimals)
        human { it.copy(animals = it.animals + Animal(3, AnimalKind.CHICKEN)) }
        game.act(Action.Sleep)

        val lines = assertNotNull(world.ui.night).livestock
        assertEquals(
            listOf(
                SummaryLine("Your hens laid 2 eggs"),
                SummaryLine("1 animal went hungry: no growth, fewer hearts", kind = LineKind.Danger),
            ),
            lines,
        )
    }

    @Test
    fun noAnimalsNoAnimalLines() = runTest {
        human { it.copy(animals = emptyList()) }
        val world = world()
        game.act(Action.Sleep)

        assertTrue(assertNotNull(world.ui.night).livestock.isEmpty())
    }

    private companion object {
        val PEN_SPOT = Tile(14, 1)
    }
}
