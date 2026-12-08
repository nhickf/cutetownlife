package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Animal
import com.creativegrpcx.cutetownlife.core.sim.AnimalKind
import com.creativegrpcx.cutetownlife.core.sim.Chore
import com.creativegrpcx.cutetownlife.core.sim.ChoreResult
import com.creativegrpcx.cutetownlife.core.sim.Friendship
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Partner
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Plot
import com.creativegrpcx.cutetownlife.core.sim.RingTier
import com.creativegrpcx.cutetownlife.core.sim.Spouse
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.friendshipWith
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.ui.GreetingWeather
import com.creativegrpcx.cutetownlife.core.ui.choreLines
import com.creativegrpcx.cutetownlife.core.ui.separationCard
import com.creativegrpcx.cutetownlife.core.ui.spouseGreeting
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

/**
 * Married life on screen (CTL-906, D-1303): the spouse's talk box and its Chore button, the chore sheet's options,
 * reasons and the SetChore it sends, the morning card's chore line, the profile's chore and Separate.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MarriedLifeViewModelTest {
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
    fun openTheSlot() = runTest {
        fake.open(1)
        human {
            it.copy(
                cash = 20_000,
                stamina = 500,
                plots = it.plots.map { Plot.Empty },
                animals = emptyList(),
                friendship = it.friendship + ("ivy" to Friendship(1_000, met = true)),
            )
        }
    }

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

    private fun marriedToIvy(movedIn: Boolean = true, chore: Chore? = null, everyDay: Boolean = false) = human {
        it.copy(spouse = Spouse("ivy", engine.date, RingTier.SIMPLE, movedIn, chore, everyDay))
    }

    private fun planted() = human {
        it.copy(
            plots = it.plots.mapIndexed { index, plot ->
                if (index == 0) Plot.Growing(ItemIds.TOMATO, 1, false, 10, 20, 0) else plot
            },
        )
    }

    private suspend fun at(clock: Clock) {
        fake.act(Action.Wait(clock.minutes - player.clock.minutes))
        game.sent.clear()
    }

    private suspend fun TestScope.talkingToIvy(): WorldViewModel {
        at(Clock.at(8, 30))
        val world = world()
        world.onAction(WorldAction.Moved(Tile(8, 2)))
        world.onAction(WorldAction.Use)
        assertEquals("ivy", world.ui.talk?.villagerId, "the talk box is open with Ivy")
        game.sent.clear()
        return world
    }

    private val WorldViewModel.sheet get() = assertNotNull(ui.choreSheet)

    // The talk box.

    @Test
    fun theChoreButtonIsOnlyForAMovedInSpouse() = runTest {
        val world = talkingToIvy()
        assertNull(world.ui.talk?.chore, "a friend")
        human { it.copy(partner = Partner("ivy", engine.date)) }
        assertNull(world.ui.talk?.chore, "dating")
        assertEquals("Date", world.ui.talk?.date)
        human { it.copy(partner = null) }
        marriedToIvy(movedIn = false)
        assertNull(world.ui.talk?.chore, "married, not moved in yet")
        world.onAction(WorldAction.OpenChore)
        assertNull(world.ui.choreSheet, "nothing opens before she moves in")

        marriedToIvy()
        val talk = assertNotNull(world.ui.talk)
        assertEquals("Chore", talk.chore)
        assertNull(talk.date, "the engine dates only a partner: Chore takes the Date slot")
        assertEquals("Married", talk.bond)
    }

    @Test
    fun theSpouseGreetsYouWithTheirMarriedLine() = runTest {
        val world = talkingToIvy()
        marriedToIvy()
        assertEquals(spouseGreeting("ivy", engine.greetingWeather()), world.ui.talk?.line)
        assertTrue(
            world.ui.talk?.line in GreetingWeather.entries.map { spouseGreeting("ivy", it) },
            "one of Ivy's three greetings",
        )
    }

    // The chore sheet.

    @Test
    fun theSheetDisablesWhatTheEngineRefuses() = runTest {
        marriedToIvy()
        val world = talkingToIvy()
        world.onAction(WorldAction.OpenChore)
        assertEquals("A chore for Ivy", world.sheet.title)
        assertEquals(listOf("Water the crops", "Feed the animals"), world.sheet.options.map { it.label })
        assertEquals(listOf("No crops planted", "No animals"), world.sheet.options.map { it.blocked })
        assertEquals("No crops planted", world.sheet.blocked, "the first is selected; Ask is Disabled with why")
        assertTrue(world.sheet.everyDay)
        assertNull(world.sheet.asked)

        world.onAction(WorldAction.AskChore)
        assertTrue(game.sent.isEmpty(), "a blocked chore sends nothing")
        assertEquals("No crops planted", world.ui.toast?.message)
        assertEquals(ToastType.Warning, world.ui.toast?.type)

        planted()
        assertNull(world.sheet.blocked)
        assertEquals(listOf(null, "No animals"), world.sheet.options.map { it.blocked })
        world.onAction(WorldAction.ChooseChore(Chore.FEED_ANIMALS))
        assertEquals("No animals", world.sheet.blocked)
        human { it.copy(animals = listOf(Animal(1, AnimalKind.CHICKEN))) }
        assertNull(world.sheet.blocked)
        assertEquals(Chore.FEED_ANIMALS, world.sheet.options.single { it.selected }.chore)
    }

    @Test
    fun theSheetSaysWhenTheChoreRuns() = runTest {
        marriedToIvy()
        planted()
        val world = talkingToIvy()
        world.onAction(WorldAction.OpenChore)
        assertEquals("Tomorrow at 6:00", world.sheet.runs, "asked after 06:00")
        val early = player.copy(clock = Clock.at(5, 30))
        assertEquals("Today at 6:00", engine.choreRuns(early))
        val doneToday = early.copy(spouse = early.spouse?.copy(choreDoneOn = engine.date))
        assertEquals("Tomorrow at 6:00", engine.choreRuns(doneToday), "one chore a day")
    }

    @Test
    fun askSendsSetChoreAndTheSpouseSaysSo() = runTest {
        marriedToIvy()
        planted()
        val world = talkingToIvy()
        world.onAction(WorldAction.OpenChore)
        world.onAction(WorldAction.ChooseChore(Chore.WATER_CROPS))
        world.onAction(WorldAction.ChooseChoreEveryDay(false))
        assertEquals(false, world.sheet.everyDay)
        world.onAction(WorldAction.AskChore)

        assertEquals(listOf<Action>(Action.SetChore(Chore.WATER_CROPS, everyDay = false)), game.sent.toList())
        assertNull(world.ui.choreSheet, "the sheet closes")
        assertEquals(choreLines("ivy", Chore.WATER_CROPS)?.asked, world.ui.talk?.line)
        assertEquals("I'll water the crops at six, before my shift.", world.ui.talk?.line)
        assertEquals(Chore.WATER_CROPS, player.spouse?.chore)

        world.onAction(WorldAction.OpenChore)
        assertEquals("Asked: Water the crops · just today", world.sheet.asked)
        assertEquals(false, world.sheet.everyDay, "the sheet opens on what was asked")
    }

    @Test
    fun backClosesTheSheetFirst() = runTest {
        marriedToIvy()
        val world = talkingToIvy()
        world.onAction(WorldAction.OpenChore)
        world.onAction(WorldAction.Back)
        assertNull(world.ui.choreSheet)
        assertNotNull(world.ui.talk, "back to the talk box")
        world.onAction(WorldAction.OpenChore)
        world.onAction(WorldAction.CloseChore)
        assertNull(world.ui.choreSheet)
        assertTrue(game.sent.isEmpty())
    }

    // The morning.

    @Test
    fun theMorningCardSaysWhatTheChoreDid() = runTest {
        marriedToIvy(chore = Chore.WATER_CROPS, everyDay = true)
        planted()
        val world = world()
        game.act(Action.Sleep)
        val result = assertNotNull(player.morning?.chore, "the chore ran at 06:00")
        val line = assertNotNull(choreMorningLine("ivy", result))
        assertEquals(line, world.ui.morning?.today?.first())
        assertTrue(line.startsWith("Ivy"))
    }

    @Test
    fun theMorningLineNamesWhatWasDoneOrWhatLacked() {
        assertEquals(
            "Ivy: \"Crops watered at six. Your can could use a rest.\" Watered 6 plots.",
            choreMorningLine("ivy", ChoreResult(Chore.WATER_CROPS, done = 6)),
        )
        assertEquals(
            "Ivy: \"The animals ate well at six. Everyone's healthy.\" Fed 1 animal.",
            choreMorningLine("ivy", ChoreResult(Chore.FEED_ANIMALS, done = 1)),
        )
        assertEquals(
            "Ivy: \"The feed ran out. A few of them went without.\" Fed 1, 2 without feed.",
            choreMorningLine("ivy", ChoreResult(Chore.FEED_ANIMALS, done = 1, short = 2)),
        )
        assertEquals(
            "Ivy found the crops already watered.",
            choreMorningLine("ivy", ChoreResult(Chore.WATER_CROPS, done = 0)),
        )
        assertNull(choreMorningLine("pilar", ChoreResult(Chore.WATER_CROPS, done = 1)), "no words, no line")
    }

    @Test
    fun noChoreNoLine() = runTest {
        marriedToIvy()
        val world = world()
        game.act(Action.Sleep)
        assertNull(player.morning)
        assertTrue(world.ui.morning?.today.orEmpty().none { it.startsWith("Ivy") })
    }

    // The People profile and separating.

    @Test
    fun theProfileShowsTheChoreAndSeparate() = runTest {
        marriedToIvy(chore = Chore.FEED_ANIMALS, everyDay = true)
        val profile = assertNotNull(engine.phonePeople(player, PeopleTab.All, "ivy").open)
        assertEquals(listOf("Married · since Dry 1", "Chore: Feed the animals · every day"), profile.datingLines)
        assertEquals("Separate", profile.separate)
        assertNull(profile.breakUp)

        marriedToIvy()
        assertEquals("No chore asked", engine.phonePeople(player, PeopleTab.All, "ivy").open?.datingLines?.last())
        marriedToIvy(movedIn = false)
        assertEquals("Moves in tonight", engine.phonePeople(player, PeopleTab.All, "ivy").open?.datingLines?.last())

        human { it.copy(spouse = null, partner = Partner("ivy", engine.date)) }
        assertNull(engine.phonePeople(player, PeopleTab.All, "ivy").open?.separate, "dating: Break up, not Separate")
    }

    @Test
    fun separateAsksWithTheCardThenSendsTheAction() = runTest {
        marriedToIvy(chore = Chore.WATER_CROPS)
        val world = world()
        world.onAction(WorldAction.AskSeparate("pilar"))
        assertNull(world.ui.separate, "not your spouse: no card")

        world.onAction(WorldAction.AskSeparate("ivy"))
        val card = assertNotNull(world.ui.separate)
        val words = separationCard("ivy")
        assertEquals("Separate from Ivy?", card.title)
        assertEquals(words.lines.joinToString(" "), card.message)
        assertEquals("Separate", card.confirm)
        assertEquals("Not now", card.dismiss)

        world.onAction(WorldAction.Back)
        assertNull(world.ui.separate, "Back answers the card first")
        world.onAction(WorldAction.AskSeparate("ivy"))
        world.onAction(WorldAction.ConfirmSeparate(separate = false))
        assertNull(world.ui.separate)
        assertTrue(game.sent.isEmpty())
        assertNotNull(player.spouse)

        world.onAction(WorldAction.AskSeparate("ivy"))
        world.onAction(WorldAction.ConfirmSeparate(separate = true))
        assertEquals(listOf<Action>(Action.Separate), game.sent.toList())
        assertNull(player.spouse)
        assertEquals("Ivy went back home.", world.ui.toast?.message)
        assertEquals(1_000, player.friendshipWith("ivy").points, "the friendship stays")
    }
}
