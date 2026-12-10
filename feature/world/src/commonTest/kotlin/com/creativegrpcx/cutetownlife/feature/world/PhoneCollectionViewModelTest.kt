package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.designsystem.ToastType
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.BookEntry
import com.creativegrpcx.cutetownlife.core.sim.Candidacy
import com.creativegrpcx.cutetownlife.core.sim.CollectionSet
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Plot
import com.creativegrpcx.cutetownlife.core.sim.Quality
import com.creativegrpcx.cutetownlife.core.sim.Seat
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.collectionEntries
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.ui.entryKind
import com.creativegrpcx.cutetownlife.core.ui.firstFindToast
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
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/** The phone's Collection app (CTL-946, D-1201): the tile, the pages, an entry, the toast and the cards. */
@OptIn(ExperimentalCoroutinesApi::class)
class PhoneCollectionViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    private val game = FakeGameRepository()

    @BeforeTest
    fun openTheSlot() = runTest { game.open(1) }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value

    private val WorldViewModel.tile
        get() = (ui.phone as PhoneSheet.Home).home.tiles.first { it.app == PhoneApp.Collection }

    private val WorldViewModel.book get() = (ui.phone as PhoneSheet.CollectionApp).book

    private val player get() = game.game.value!!.player

    private val crops = collectionEntries(CollectionSet.CROPS)

    private fun human(change: (Player) -> Player) = game.update { s ->
        s.copy(players = s.players.map { if (it.human) change(it) else it })
    }

    /** [ids] found on [day] at [best], [count] of each. */
    private fun found(vararg ids: String, best: Quality = Quality.NORMAL, day: Int = 1, count: Long = 1) = human { p ->
        p.copy(book = p.book + ids.associateWith { BookEntry(day, best, count) })
    }

    private fun WorldViewModel.openBook() {
        onAction(WorldAction.OpenPhone)
        onAction(WorldAction.OpenPhoneApp(PhoneApp.Collection))
    }

    // ---- The tile --------------------------------------------------------------------------------------------------

    @Test
    fun theTileIsTheTenthAndOpensTheApp() = runTest {
        val world = world()
        world.onAction(WorldAction.OpenPhone)
        val tiles = (world.ui.phone as PhoneSheet.Home).home.tiles
        // CTL-953 added the Camera after it.
        assertEquals(11, tiles.size)
        assertEquals(PhoneApp.Collection, tiles[9].app)
        assertFalse(world.tile.muted)
        assertNull(world.tile.badge, "an empty book has nothing new")

        world.onAction(WorldAction.OpenPhoneApp(PhoneApp.Collection))
        assertNull(world.ui.toast, "it opens: no 'Coming soon'")
        assertEquals(CollectionSet.CROPS, world.book.set)
    }

    @Test
    fun newAppearsAfterAFindAndClearsWhenTheAppIsOpenedAndIsSaved() = runTest {
        val world = world()
        found(crops[0])
        world.onAction(WorldAction.OpenPhone)
        assertEquals("NEW", world.tile.badge, "a find this session, though it was found today")

        world.onAction(WorldAction.OpenPhoneApp(PhoneApp.Collection))
        assertEquals(game.game.value!!.state.date.day, game.game.value!!.tutorial.bookSeenDay, "saved with the slot")
        world.onAction(WorldAction.PhoneBackToHome)
        assertNull(world.tile.badge)

        // A later find the same day is new again, and one on a later day shows after a restart too.
        found(crops[1])
        assertEquals("NEW", world.tile.badge)
    }

    @Test
    fun newFollowsTheSavedDayForFindsBeforeTheSession() = runTest {
        found(crops[0], day = 3)
        val world = world()
        world.onAction(WorldAction.OpenPhone)
        assertEquals("NEW", world.tile.badge, "never opened, and the book isn't empty")

        game.updateTutorial(game.game.value!!.tutorial.copy(bookSeenDay = 3))
        assertNull(world.tile.badge, "opened on the day of the find")

        found(crops[1], day = 4)
        assertEquals("NEW", world.tile.badge, "a find after the day it was last opened")
    }

    // ---- The pages --------------------------------------------------------------------------------------------------

    @Test
    fun theCropsPageHasTheSetLineTheBonusAndAGridInOrder() = runTest {
        val world = world()
        found(crops[0], best = Quality.GOLD)
        found(crops[2], best = Quality.SILVER)
        found(crops[3])
        world.openBook()
        val page = world.book
        assertEquals("Crop log · 3 of ${crops.size}", page.setLine)
        assertEquals("Seeds cost 5% less", page.bonus)
        assertFalse(page.complete)
        assertEquals(crops, page.cells.map { it.itemId }, "the set's order")
        assertEquals(listOf(true, false, true, true) + List(crops.size - 4) { false }, page.cells.map { it.found })
        assertEquals(Quality.GOLD, page.cells[0].best)
        assertEquals(Quality.SILVER, page.cells[2].best)
        assertEquals(Quality.NORMAL, page.cells[3].best)
        assertEquals("?", page.cells[1].name, "not found: a question mark, never the name")
        assertNull(page.cells[1].sprite)
        assertNull(page.cells[1].best)
        assertEquals(3f / crops.size, page.fraction)
    }

    @Test
    fun theDeepFindsHaveTheirPicturesAndTheirHints() = runTest {
        // CTL-963: our art v33 for the deep cave finds (the ruby is the jeweler's), a fossil's hint never says the name.
        val world = world()
        found(ItemIds.GOLD_ORE, ItemIds.JADE, ItemIds.SHELL_FOSSIL, ItemIds.RUBY)
        world.openBook()
        world.onAction(WorldAction.SelectBookTab(CollectionSet.MINED))
        val cells = world.book.cells.associateBy { it.itemId }
        assertEquals("Mined/Gold ore", cells.getValue(ItemIds.GOLD_ORE).sprite)
        assertEquals("Mined/Jade", cells.getValue(ItemIds.JADE).sprite)
        assertEquals("Mined/Shell fossil", cells.getValue(ItemIds.SHELL_FOSSIL).sprite)
        assertEquals("Item/Ruby", cells.getValue(ItemIds.RUBY).sprite)
        assertEquals("Jade", cells.getValue(ItemIds.JADE).name)
        val fern = cells.getValue(ItemIds.FERN_FOSSIL)
        assertFalse(fern.found)
        assertNull(fern.sprite)
        assertEquals("Mined/Fern fossil", minedSprite(ItemIds.FERN_FOSSIL))
        assertNull(minedSprite(ItemIds.STONE), "the older finds have no art yet")
        world.onAction(WorldAction.OpenBookEntry(ItemIds.FERN_FOSSIL))
        assertEquals("Something old, deep down.", world.book.entry?.hint)
        world.onAction(WorldAction.OpenBookEntry(ItemIds.JADE))
        assertEquals("Mined · floors 21–40", world.book.entry?.kind)
        assertEquals("Mined/Jade", world.book.entry?.sprite)
    }

    @Test
    fun eachTabShowsItsSetLineAndGrid() = runTest {
        val world = world()
        val fish = collectionEntries(CollectionSet.FISH)
        found(fish[0], fish[1])
        world.openBook()
        listOf(
            CollectionSet.CROPS to "Crop log",
            CollectionSet.FISH to "Fish log",
            CollectionSet.MINED to "Mined log",
            CollectionSet.DISHES to "Dish log",
        ).forEach { (set, title) ->
            world.onAction(WorldAction.SelectBookTab(set))
            val ids = collectionEntries(set)
            assertEquals(set, world.book.set)
            assertTrue(world.book.setLine.startsWith("$title · "), world.book.setLine)
            assertEquals(ids, world.book.cells.map { it.itemId })
        }
        world.onAction(WorldAction.SelectBookTab(CollectionSet.FISH))
        assertEquals("Fish log · 2 of ${fish.size}", world.book.setLine)
        assertEquals(listOf(true, true), world.book.cells.take(2).map { it.found })
        assertEquals("Rare fish bite 5% more often", world.book.bonus)
        assertNull(world.book.cells[0].sprite, "fish have no icon yet: the name stands in")
        assertTrue(world.book.cells[0].name != "?")
        assertEquals(listOf("Crops", "Fish", "Mined", "Dishes"), CollectionSet.entries.map { it.tabLabel() })
    }

    @Test
    fun aCompleteSetSaysWhatItGives() = runTest {
        val world = world()
        found(*crops.toTypedArray())
        human { it.copy(setsComplete = mapOf(CollectionSet.CROPS to 1)) }
        world.openBook()
        assertTrue(world.book.complete)
        assertEquals("Complete: seeds cost 5% less", world.book.bonus)
        assertEquals("Crop log · ${crops.size} of ${crops.size}", world.book.setLine)
        assertEquals(1f, world.book.fraction)
    }

    // ---- An entry ---------------------------------------------------------------------------------------------------

    @Test
    fun anEntryShowsItsFactsAndThreeQualityPages() = runTest {
        val world = world()
        human { it.copy(book = it.book + (ItemIds.TOMATO to BookEntry(9, Quality.SILVER, 120))) }
        world.openBook()
        world.onAction(WorldAction.OpenBookEntry(ItemIds.TOMATO))
        val entry = assertNotNull(world.book.entry)
        assertTrue(entry.found)
        assertEquals("Tomato", entry.name)
        assertEquals(entryKind(ItemIds.TOMATO, game.game.value!!.state.tunables), entry.kind)
        assertEquals("First found Dry 9, year 1", entry.firstFound)
        assertEquals("You have grown 120 kg", entry.count)
        assertEquals(listOf("Normal", "Silver", "Gold"), entry.pages.map { it.label })
        assertEquals(listOf("Found", "Found", "Not yet"), entry.pages.map { it.line })
        assertEquals("crop/tomato/5", entry.sprite)
    }

    @Test
    fun aNotFoundEntryShowsOnlyItsHint() = runTest {
        val world = world()
        world.openBook()
        world.onAction(WorldAction.SelectBookTab(CollectionSet.FISH))
        world.onAction(WorldAction.OpenBookEntry("milkfish"))
        val entry = assertNotNull(world.book.entry)
        assertFalse(entry.found)
        assertEquals("River · Fishing 2 and a bangka", entry.hint)
        assertNull(entry.name)
        assertNull(entry.sprite)
        assertNull(entry.kind)
        assertNull(entry.firstFound)
        assertNull(entry.count)
        assertTrue(entry.pages.isEmpty())
        assertFalse("milkfish" in entry.hint.orEmpty().lowercase())
        // The legendary fish says only "???".
        world.onAction(WorldAction.OpenBookEntry("giant_grouper"))
        assertEquals("???", world.book.entry?.hint)
    }

    @Test
    fun backGoesToTheGridThenHomeAndAnOddIdOpensNothing() = runTest {
        val world = world()
        found(ItemIds.TOMATO)
        world.openBook()
        world.onAction(WorldAction.OpenBookEntry("milkfish"))
        assertNull(world.book.entry, "an id of another page opens nothing")
        world.onAction(WorldAction.OpenBookEntry(ItemIds.TOMATO))
        assertNotNull(world.book.entry)
        world.onAction(WorldAction.Back)
        assertNull(world.book.entry)
        assertTrue(world.ui.phone is PhoneSheet.CollectionApp)
        world.onAction(WorldAction.Back)
        assertTrue(world.ui.phone is PhoneSheet.Home)
    }

    // ---- The toast and the first-find card ---------------------------------------------------------------------------

    private fun ripeTomato() = human {
        it.copy(plots = it.plots.toMutableList().also { plots -> plots[0] = Plot.Ready(ItemIds.TOMATO, 3, 18, 0) })
    }

    @Test
    fun aHarvestsFirstFindToastsAndShowsTheCardFor3Seconds() = runTest {
        val world = world()
        ripeTomato()
        game.act(Action.Harvest(0))
        assertNotNull(world.ui.firstFind, "the card shows at once")
        advanceTimeBy(WorldViewModel.FIND_TOAST_DELAY_MS + 1)
        assertEquals("New in your book: tomato", world.ui.toast?.message)
        assertEquals(ToastType.Positive, world.ui.toast?.type)
        val card = assertNotNull(world.ui.firstFind)
        assertEquals(ItemIds.TOMATO, card.itemId)
        assertEquals("New find: Tomato", card.card.title)
        assertEquals("Crop log 1 of ${crops.size}", card.card.progress)
        assertEquals(false, world.ui.holdsWalking, "the card never holds walking")

        advanceTimeBy(1_700)
        assertNotNull(world.ui.firstFind)
        advanceTimeBy(200)
        runCurrent()
        assertNull(world.ui.firstFind, "gone after 3 s")
    }

    @Test
    fun theSecondEntryOfASetToastsButShowsNoCard() = runTest {
        val world = world()
        found(crops[0])
        advanceTimeBy(3_100)
        assertNull(world.ui.firstFind)
        found(crops[1])
        advanceTimeBy(WorldViewModel.FIND_TOAST_DELAY_MS + 1)
        assertEquals(firstFindToast(crops[1]), world.ui.toast?.message)
        assertNull(world.ui.firstFind, "the card is for the first entry of a set only")
        // The first entry of another set does show one.
        found(collectionEntries(CollectionSet.FISH)[0])
        assertEquals(CollectionSet.FISH, world.ui.firstFind?.set)
    }

    @Test
    fun severalFindsAtOnceMakeOneToast() = runTest {
        val world = world()
        found(crops[0], crops[1])
        advanceTimeBy(WorldViewModel.FIND_TOAST_DELAY_MS + 1)
        assertTrue(world.ui.toast!!.message.endsWith("(+1 more)"), world.ui.toast!!.message)
    }

    @Test
    fun aTapOnTheCardOpensItsEntry() = runTest {
        val world = world()
        ripeTomato()
        game.act(Action.Harvest(0))
        assertNotNull(world.ui.firstFind)
        world.onAction(WorldAction.OpenFirstFind)
        assertNull(world.ui.firstFind)
        assertEquals(ItemIds.TOMATO, world.book.entry?.itemId)
        assertEquals(CollectionSet.CROPS, world.book.set)
        assertEquals(game.game.value!!.state.date.day, game.game.value!!.tutorial.bookSeenDay)
    }

    // ---- The set-complete card -----------------------------------------------------------------------------------------

    private fun completeCrops(day: Int) {
        found(*crops.toTypedArray(), day = day)
        human { it.copy(setsComplete = mapOf(CollectionSet.CROPS to day)) }
    }

    @Test
    fun aSetCompletedTodayHasItsCardAfterTheNightAndBeforeTheMorningCard() = runTest {
        val world = world()
        human { it.copy(clock = Clock.at(21, 0)) }
        completeCrops(day = game.game.value!!.state.date.day)
        game.act(Action.Sleep)
        assertNotNull(world.ui.night)
        assertEquals(
            listOf(SetCompleteUi(CollectionSet.CROPS, "Crop log complete!", "From now on seeds cost 5% less")),
            world.ui.setComplete,
        )
        assertNotNull(world.ui.morning, "the morning card waits behind it")
        assertNull(world.ui.tip, "no tip over the cards")

        world.onAction(WorldAction.DismissNight)
        assertEquals(1, world.ui.setComplete.size)
        world.onAction(WorldAction.DismissSetComplete)
        assertTrue(world.ui.setComplete.isEmpty())
        assertNotNull(world.ui.morning)
    }

    @Test
    fun aSetCompletedEarlierMakesNoCard() = runTest {
        val world = world()
        human { it.copy(clock = Clock.at(21, 0)) }
        completeCrops(day = game.game.value!!.state.date.day - 1)
        game.act(Action.Sleep)
        assertTrue(world.ui.setComplete.isEmpty())
    }

    @Test
    fun theSetCardComesAfterTheElectionResultsAndTheFirstStepsPutThemAwayInOrder() = runTest {
        val world = world()
        game.update { it.copy(date = GameDate(112)) }
        human { it.copy(clock = Clock.at(21, 0), stamina = 500, reputation = 100) }
        game.update {
            it.copy(
                offices = it.offices.copy(
                    candidates = it.offices.candidates + Candidacy(player.id, Seat.COUNCILOR, null, filedOn = 112),
                ),
            )
        }
        completeCrops(day = 112)
        game.act(Action.Sleep)
        assertNotNull(world.ui.electionResults)
        assertEquals(1, world.ui.setComplete.size)
        assertNotNull(world.ui.morning)

        world.onAction(WorldAction.DismissNight)
        world.onAction(WorldAction.Moved(Tile(13, 3)))
        assertNull(world.ui.electionResults, "the election's card goes first")
        assertEquals(1, world.ui.setComplete.size)
        world.onAction(WorldAction.Moved(Tile(14, 3)))
        assertTrue(world.ui.setComplete.isEmpty(), "then the set's")
        assertNotNull(world.ui.morning, "the morning card is last")
    }
}
