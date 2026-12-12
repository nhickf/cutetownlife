package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.NewGame
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Animal
import com.creativegrpcx.cutetownlife.core.sim.AnimalKind
import com.creativegrpcx.cutetownlife.core.sim.FairCategory
import com.creativegrpcx.cutetownlife.core.sim.FairCategoryResult
import com.creativegrpcx.cutetownlife.core.sim.FairPlace
import com.creativegrpcx.cutetownlife.core.sim.FairResult
import com.creativegrpcx.cutetownlife.core.sim.FairVillage
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.Stall
import com.creativegrpcx.cutetownlife.core.sim.TownLevel
import com.creativegrpcx.cutetownlife.core.sim.animalFairScore
import com.creativegrpcx.cutetownlife.core.sim.stallFairScore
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
 * The fair's prize animal and best stall on screen (CTL-1029, D-1504): the Fair tab's four categories, the animal
 * picker, the stall's Enter and its two parts, the refusals in words, the animals sheet while entered, and the results
 * card's four rankings.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FairAnimalStallViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    private val game = FakeGameRepository()

    private val cool5 = GameDate(3 * GameDate.DAYS_PER_SEASON + 5)

    @BeforeTest
    fun aNewButcher() = runTest { game.newGame(1, NewGame(role = Role.BUTCHER)) }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val engine get() = game.game.value!!.state
    private val me get() = game.game.value!!.player

    private fun human(change: (Player) -> Player) {
        game.update { s -> s.copy(players = s.players.map { if (it.human) change(it) else it }) }
    }

    private fun WorldViewModel.openBoard() {
        onAction(WorldAction.Moved(Tile(11, 0)))
        onAction(WorldAction.Moved(Tile(6, 2)))
        onAction(WorldAction.OpenTownBoard)
        onAction(WorldAction.SelectTownBoardTab(TownBoardTab.Fair))
    }

    /** A Town on Cool 5 at 9:00; a happy pig fed two days (88), a hen (60), a chick; a stall with 12 regulars. */
    private fun town(level: TownLevel = TownLevel.TOWN, at: Clock = Clock.at(9, 0)) {
        game.update { it.copy(townLevel = level, date = cool5) }
        val adult = engine.tunables.livestock.chickenAdultFedDays
        human {
            it.copy(
                clock = at,
                stamina = 100,
                animals = listOf(
                    Animal(7, AnimalKind.PIG, fedDays = 21, fedToday = true, happiness = 80, fedYesterday = true),
                    Animal(8, AnimalKind.CHICKEN, fedDays = adult, happiness = 50),
                    Animal(9, AnimalKind.CHICKEN, fedDays = 0, happiness = 100),
                ),
                stall = Stall(),
                regulars = 12,
                soldYesterday = mapOf("pork" to 40L),
            )
        }
    }

    private fun fair() = assertNotNull(engine.townBoard(me).fair)

    private fun FairRowUi.row(category: FairCategory) = categories.first { it.category == category }

    // ---- The Fair tab -----------------------------------------------------------------------------------------------

    @Test
    fun theFairTabListsFourCategories() = runTest {
        town()
        assertEquals(
            listOf("Best crop", "Best dish", "Prize animal", "Best stall"),
            fair().categories.map { it.title },
        )
    }

    @Test
    fun theAnimalRowPreviewsYourBestAnimal() = runTest {
        town()
        val pig = me.animals.first { it.id == 7 }
        assertEquals(88, engine.tunables.animalFairScore(pig))
        val row = fair().row(FairCategory.ANIMAL)
        assertEquals("A villager's entry", row.entry)
        assertEquals("Your best pig · 88", row.preview)
        assertNull(row.blocked)
        assertTrue(row.canEnter)
    }

    @Test
    fun theStallRowShowsItsScoreAndTwoParts() = runTest {
        town()
        assertEquals(62, engine.tunables.stallFairScore(me))
        val row = fair().row(FairCategory.STALL)
        assertEquals("Your stall · 62", row.preview)
        assertEquals("12 regulars +24 · 40 sold yesterday +8", row.parts)
        assertTrue(row.canEnter)
    }

    @Test
    fun theRowsAreDisabledWithTheEnginesWords() = runTest {
        town(at = Clock.at(18, 0))
        assertEquals("Hall open 8:00 to 17:00", fair().row(FairCategory.ANIMAL).blocked)
        assertEquals("Hall open 8:00 to 17:00", fair().row(FairCategory.STALL).blocked)
        town()
        human { it.copy(stall = null, animals = it.animals.filter { a -> a.id == 9 }) }
        val animal = fair().row(FairCategory.ANIMAL)
        assertEquals("No grown animals", animal.blocked)
        assertNull(animal.preview)
        assertFalse(animal.canEnter)
        val stall = fair().row(FairCategory.STALL)
        assertEquals("No stall to enter", stall.blocked)
        assertNull(stall.preview)
        assertNull(stall.parts)
        assertEquals("Not grown yet", engine.fairRefusalLine(Rejection.NotGrown(9)))
        assertEquals("Can't enter now", engine.fairRefusalLine(Rejection.AtTheFair(9)))
    }

    // ---- The animal picker ------------------------------------------------------------------------------------------

    @Test
    fun thePickerListsGrownAnimalsBestFirst() = runTest {
        town()
        val sheet = engine.fairEntrySheet(me, FairCategory.ANIMAL)
        assertEquals("Regional fair · Prize animal", sheet.title)
        assertEquals(listOf("Pig 7", "Hen 8"), sheet.animals.map { it.name }, "the chick isn't grown")
        assertEquals(listOf(88, 60), sheet.animals.map { it.score })
        assertEquals("Happiness 80 · fed two days +10", sheet.animals[0].parts)
        assertEquals("Happiness 50", sheet.animals[1].parts)
        assertEquals(4, sheet.animals[0].hearts)
        assertEquals(7, sheet.animalChoice?.id, "the best preselected")
        assertTrue(sheet.rows.isEmpty())
        assertNull(sheet.status)
        assertTrue(sheet.canEnter)
        assertEquals(8, engine.fairEntrySheet(me, FairCategory.ANIMAL, chosenAnimal = 8).animalChoice?.id)
    }

    @Test
    fun pickingAndEnteringAnAnimalThroughTheBoard() = runTest {
        town()
        val world = world()
        world.openBoard()
        world.onAction(WorldAction.OpenFairEntry(FairCategory.ANIMAL))
        assertNotNull(world.ui.townBoard?.fairEntry)
        world.onAction(WorldAction.SelectFairAnimal(8))
        assertEquals(8, world.ui.townBoard?.fairEntry?.animalChoice?.id)
        world.onAction(WorldAction.EnterFair)
        val entry = assertNotNull(engine.fairEntries.singleOrNull())
        assertEquals(FairCategory.ANIMAL, entry.category)
        assertEquals(8, entry.animalId)
        assertNull(world.ui.townBoard?.fairEntry, "back on the board")
        assertEquals("Entered hen in prize animal · 60.", world.ui.toast?.message)
        val row = world.ui.townBoard!!.fair!!.row(FairCategory.ANIMAL)
        assertEquals("Hen · You · 60", row.entry)
        assertNull(row.preview)
        assertEquals("You've entered already", row.blocked)
        // The sheet now says you're in.
        world.onAction(WorldAction.OpenFairEntry(FairCategory.ANIMAL))
        val again = world.ui.townBoard!!.fairEntry!!
        assertEquals("Yours: Hen · 60", again.entered)
        assertFalse(again.canEnter)
    }

    @Test
    fun enteringTheStallFromItsRow() = runTest {
        town()
        val world = world()
        world.openBoard()
        world.onAction(WorldAction.EnterFairStall)
        val entry = assertNotNull(engine.fairEntries.singleOrNull())
        assertEquals(FairCategory.STALL, entry.category)
        assertEquals(62, entry.score)
        assertEquals("Entered stall in best stall · 62.", world.ui.toast?.message)
        val row = world.ui.townBoard!!.fair!!.row(FairCategory.STALL)
        assertEquals("Stall · You · 62", row.entry)
        assertFalse(row.canEnter)
        // A second press sends nothing.
        world.onAction(WorldAction.EnterFairStall)
        assertEquals(1, engine.fairEntries.size)
    }

    // ---- The animals sheet ------------------------------------------------------------------------------------------

    @Test
    fun anEnteredAnimalIsAtTheFairOnTheSheet() = runTest {
        town()
        game.act(Action.EnterRegionalFairAnimal(7))
        val sheet = engine.animalsSheet(me, AnimalPlace.Pen)
        val pig = sheet.rows.single { it.id == 7 }
        assertEquals("At the fair on Cool 20", pig.atFair)
        assertEquals("At the fair", pig.butcher?.blocked?.label)
        assertEquals("At the fair", pig.sellLive?.blocked?.label)
        assertEquals("Pig 7 is entered in the regional fair until Cool 20.", pig.butcher?.blocked?.detail)
        val hen = engine.animalsSheet(me, AnimalPlace.Coop).rows.single { it.id == 8 }
        assertNull(hen.atFair)
        assertNull(hen.butcher?.blocked)
    }

    // ---- The results card -------------------------------------------------------------------------------------------

    @Test
    fun theResultsCardShowsTheFourRankings() = runTest {
        town()
        val others = { a: Int, b: Int, c: Int ->
            listOf(
                FairPlace(FairVillage.SAN_ISIDRO, a, 0),
                FairPlace(FairVillage.MALAYA, b, 0),
                FairPlace(FairVillage.BAGUMBAYAN, c, 0),
            )
        }
        fun ranked(category: FairCategory, home: FairPlace, rest: List<FairPlace>) = FairCategoryResult(
            category,
            (listOf(home) + rest).sortedByDescending { it.score }.mapIndexed { i, p -> p.copy(place = i + 1) },
        )
        val fair = FairResult(
            listOf(
                ranked(FairCategory.CROP, FairPlace(FairVillage.HOME, 50, 0, villagerId = "pilar"), others(70, 60, 40)),
                ranked(FairCategory.DISH, FairPlace(FairVillage.HOME, 50, 0, villagerId = "mel"), others(45, 60, 40)),
                ranked(
                    FairCategory.ANIMAL,
                    FairPlace(FairVillage.HOME, 88, 0, me.id, animalKind = AnimalKind.PIG),
                    others(70, 60, 40),
                ),
                ranked(FairCategory.STALL, FairPlace(FairVillage.HOME, 62, 0, me.id), others(80, 60, 40)),
            ),
        )
        val card = engine.fairResultsCard(fair, me, "Bagong Nayon", plaqueTonight = false)
        assertEquals(
            listOf("Best crop", "Best dish", "Prize animal", "Best stall"),
            card.categories.map { it.title },
        )
        card.categories.forEach { assertEquals(4, it.rows.size) }
        val animal = card.categories[2]
        assertTrue(animal.won)
        assertEquals("Pig · You", animal.rows.first { it.home }.detail)
        assertEquals("Prize animal went to Bagong Nayon. More visitors all next year.", animal.line)
        val stall = card.categories[3]
        assertEquals("Stall · You", stall.rows.first { it.home }.detail)
        assertEquals("San Isidro took best stall this year.", stall.line)
        assertEquals("+3 reputation", card.reputation)
    }
}
