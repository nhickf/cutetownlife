package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.NewGame
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.FairCategory
import com.creativegrpcx.cutetownlife.core.sim.FairCategoryResult
import com.creativegrpcx.cutetownlife.core.sim.FairEntry
import com.creativegrpcx.cutetownlife.core.sim.FairPlace
import com.creativegrpcx.cutetownlife.core.sim.FairResult
import com.creativegrpcx.cutetownlife.core.sim.FairVillage
import com.creativegrpcx.cutetownlife.core.sim.Plaque
import com.creativegrpcx.cutetownlife.core.sim.Quality
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.TownLevel
import com.creativegrpcx.cutetownlife.core.sim.judgedScore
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
 * The regional fair on screen (CTL-999, D-1504): the town board's fair row before and after entries, the entry sheet
 * and its refusals, the calendar mark and Today's line from Town, and the results card's order and words.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RegionalFairViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    private val game = FakeGameRepository()

    private val cool5 = GameDate(3 * GameDate.DAYS_PER_SEASON + 5)
    private val cool19 = GameDate(3 * GameDate.DAYS_PER_SEASON + 19)
    private val cool20 = GameDate(3 * GameDate.DAYS_PER_SEASON + 20)

    @BeforeTest
    fun aNewWorker() = runTest {
        game.newGame(1, NewGame(role = Role.WORKER))
        game.update {
            it.copy(players = it.players.map { p -> if (p.human) p.copy(stamina = 500, cash = 5_000) else p })
        }
    }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = game, resources = TestMaps)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val engine get() = game.game.value!!.state
    private val me get() = game.game.value!!.player

    private fun WorldViewModel.openBoard() {
        onAction(WorldAction.Moved(Tile(11, 0)))
        onAction(WorldAction.Moved(Tile(6, 2)))
        onAction(WorldAction.OpenTownBoard)
    }

    /** A Town on [on] at [at] with a gold and a normal tomato in the bag. */
    private suspend fun town(on: GameDate = cool5, at: Clock = Clock.at(9, 0), level: TownLevel = TownLevel.TOWN) {
        game.update { s ->
            s.copy(
                townLevel = level,
                date = on,
                players = s.players.map { p ->
                    if (p.human) {
                        p.copy(
                            clock = at,
                            inventory = p.inventory.add("tomato", 2, on, Quality.GOLD)
                                .add("tomato", 3, on, Quality.NORMAL),
                        )
                    } else {
                        p
                    }
                },
            )
        }
    }

    // ---- The fair row -----------------------------------------------------------------------------------------------

    @Test
    fun noFairRowBelowTown() = runTest {
        town(level = TownLevel.VILLAGE)
        assertNull(engine.townBoard(me).fair)
    }

    @Test
    fun theRowBeforeEntriesSaysAVillagersEntry() = runTest {
        town()
        val fair = assertNotNull(engine.townBoard(me).fair)
        assertEquals("Regional fair", fair.title)
        assertEquals("Cool 20 · in the City · against 3 villages", fair.whenLine)
        assertEquals("Enter at the Village Hall until Cool 19, 17:00.", fair.status)
        assertEquals(
            listOf("Best crop", "Best dish", "Prize animal", "Best stall"),
            fair.categories.map { it.title },
            "CTL-1029: four categories",
        )
        fair.categories.forEach {
            assertEquals("A villager's entry", it.entry)
            assertNull(it.yours)
        }
    }

    @Test
    fun theRowAfterEntriesNamesTheVillagesBestAndYours() = runTest {
        town()
        game.update { s -> s.copy(players = s.players + me.copy(id = "p9", name = "Mara", human = false)) }
        game.update {
            it.copy(
                fairEntries = listOf(
                    FairEntry(me.id, FairCategory.CROP, "tomato", Quality.SILVER, 64, cool5.day, Clock.at(9, 0)),
                    FairEntry("p9", FairCategory.CROP, "tomato", Quality.GOLD, 86, cool5.day, Clock.at(10, 0)),
                ),
            )
        }
        val crop = engine.townBoard(me).fair!!.categories.first { it.category == FairCategory.CROP }
        assertEquals("Gold tomato · Mara · 86", crop.entry)
        assertEquals("Yours: Silver tomato · 64", crop.yours)
        val dish = engine.townBoard(me).fair!!.categories.first { it.category == FairCategory.DISH }
        assertEquals("A villager's entry", dish.entry)
    }

    @Test
    fun theRowSaysWhenEntriesOpenAndOnTheDay() = runTest {
        town(on = cool20)
        assertEquals("The fair is today. Results tonight.", engine.townBoard(me).fair!!.status)
        town(on = GameDate(5))
        assertEquals("Entries open Cool 1 to 19 at the Village Hall.", engine.townBoard(me).fair!!.status)
    }

    // ---- The entry sheet --------------------------------------------------------------------------------------------

    @Test
    fun theSheetListsTheBagsCropsWithTheBestPreselected() = runTest {
        town()
        val sheet = engine.fairEntrySheet(me, FairCategory.CROP)
        assertEquals("Regional fair · Best crop", sheet.title)
        assertEquals(2, sheet.rows.size)
        val choice = assertNotNull(sheet.choice)
        assertEquals(Quality.GOLD, choice.quality)
        assertEquals(engine.judgedScore(me.id, "tomato", Quality.GOLD), choice.score)
        assertNull(sheet.status)
        assertTrue(sheet.canEnter)
        val dishes = engine.fairEntrySheet(me, FairCategory.DISH)
        assertTrue(dishes.rows.isEmpty())
        assertEquals("No dishes in your bag.", dishes.emptyLine)
        assertFalse(dishes.canEnter)
    }

    @Test
    fun theSheetsRefusalsInWords() = runTest {
        town(at = Clock.at(18, 0))
        assertEquals("Hall open 8:00 to 17:00", engine.fairEntrySheet(me, FairCategory.CROP).status)
        town(on = cool20)
        val closed = engine.fairEntrySheet(me, FairCategory.CROP)
        assertEquals("Entries open Cool 1 to 19", closed.status)
        assertFalse(closed.canEnter)
        town(level = TownLevel.VILLAGE)
        assertEquals("The fair opens at Town level", engine.fairEntrySheet(me, FairCategory.CROP).status)
        assertEquals("Not in your bag", engine.fairRefusalLine(Rejection.NotInBag("tomato", Quality.GOLD)))
        assertEquals("You've entered already", engine.fairRefusalLine(Rejection.AlreadyEntered))
        assertEquals("Enter at the Village Hall", engine.fairRefusalLine(Rejection.NotHere("village-hall")))
        assertEquals("Not an entry for this category", engine.fairRefusalLine(Rejection.NotAnEntry("rice")))
    }

    @Test
    fun enteringThroughTheBoardSendsTheActionAndGoesBack() = runTest {
        town()
        val world = world()
        world.openBoard()
        assertNotNull(world.ui.townBoard?.fair)
        world.onAction(WorldAction.SelectTownBoardTab(TownBoardTab.Fair))
        assertEquals(TownBoardTab.Fair, world.ui.townBoard?.tab, "the fair row has its own tab")
        world.onAction(WorldAction.OpenFairEntry(FairCategory.CROP))
        val sheet = assertNotNull(world.ui.townBoard?.fairEntry)
        world.onAction(WorldAction.SelectFairEntry("tomato", Quality.NORMAL))
        assertEquals(Quality.NORMAL, world.ui.townBoard?.fairEntry?.choice?.quality)
        world.onAction(WorldAction.EnterFair)
        val entry = assertNotNull(engine.fairEntries.singleOrNull())
        assertEquals(Quality.NORMAL, entry.quality)
        assertNull(world.ui.townBoard?.fairEntry, "back on the board")
        assertEquals(TownBoardTab.Fair, world.ui.townBoard?.tab, "on the Fair tab")
        assertEquals("You · ${entry.score}", world.ui.townBoard!!.fair!!.categories[0].entry.substringAfter("· "))
        assertTrue(world.ui.toast!!.message.startsWith("Entered tomato in best crop"), world.ui.toast!!.message)
        // The sheet now says you're in, and Enter is off.
        world.onAction(WorldAction.OpenFairEntry(FairCategory.CROP))
        val again = world.ui.townBoard!!.fairEntry!!
        assertEquals("Yours: Tomato · ${entry.score}", again.entered)
        assertFalse(again.canEnter)
        assertEquals(sheet.title, again.title)
    }

    @Test
    fun backFromTheEntrySheetReturnsToTheBoard() = runTest {
        town()
        val world = world()
        world.openBoard()
        world.onAction(WorldAction.OpenFairEntry(FairCategory.DISH))
        assertNotNull(world.ui.townBoard?.fairEntry)
        world.onAction(WorldAction.Back)
        assertNotNull(world.ui.townBoard)
        assertNull(world.ui.townBoard?.fairEntry)
        world.onAction(WorldAction.Back)
        assertNull(world.ui.townBoard)
    }

    // ---- Calendar and Today -----------------------------------------------------------------------------------------

    @Test
    fun theCalendarMarksCoolTwentyOnlyFromTown() = runTest {
        town(level = TownLevel.VILLAGE)
        assertFalse(CalendarMark.Fair in engine.calendarMarks(cool20, me))
        assertTrue(engine.calendarEntries(me, cool20).none { it.kind == CalendarEntryKind.Fair })
        town()
        assertTrue(CalendarMark.Fair in engine.calendarMarks(cool20, me))
        assertFalse(CalendarMark.Fair in engine.calendarMarks(cool19, me))
        assertTrue(CalendarMark.Fair in engine.phoneCalendar(me, page = 0, selected = null).legend)
        val entry = engine.calendarEntries(me, cool20).first { it.kind == CalendarEntryKind.Fair }
        assertEquals("Regional fair", entry.title)
    }

    @Test
    fun todaySaysTheFairIsTomorrowTheDayBefore() = runTest {
        town(on = cool19)
        assertTrue(
            "Regional fair tomorrow: enter at the Village Hall until 17:00." in engine.villageToday(me),
            engine.villageToday(me).toString(),
        )
        town(on = cool5)
        assertTrue(engine.villageToday(me).none { it.startsWith("Regional fair") })
        town(on = cool19, level = TownLevel.VILLAGE)
        assertTrue(engine.villageToday(me).none { it.startsWith("Regional fair") })
    }

    // ---- The results card -------------------------------------------------------------------------------------------

    private fun result(home: FairPlace, rest: List<FairPlace>, category: FairCategory = FairCategory.CROP) =
        FairCategoryResult(category, (listOf(home) + rest).sortedBy { it.place })

    @Test
    fun aWonCategoryNamesTheVillageAndThePlaque() = runTest {
        val fair = FairResult(
            listOf(
                result(
                    FairPlace(FairVillage.HOME, 86, 1, me.id, null, "tomato", Quality.GOLD),
                    listOf(FairPlace(FairVillage.MALAYA, 70, 2), FairPlace(FairVillage.SAN_ISIDRO, 60, 3)),
                ),
                result(
                    FairPlace(FairVillage.HOME, 50, 2, villagerId = "mel"),
                    listOf(FairPlace(FairVillage.SAN_ISIDRO, 80, 1), FairPlace(FairVillage.MALAYA, 40, 3)),
                    FairCategory.DISH,
                ),
            ),
        )
        val card = engine.fairResultsCard(fair, me, "Bagong Nayon", plaqueTonight = true)
        assertEquals("Regional fair", card.title)
        val crop = card.categories[0]
        assertEquals("Best crop went to Bagong Nayon. More visitors all next year.", crop.line)
        assertEquals(listOf("Bagong Nayon", "Malaya", "San Isidro"), crop.rows.map { it.name })
        assertEquals("Gold tomato · You", crop.rows[0].detail)
        assertTrue(crop.rows[0].home)
        val dish = card.categories[1]
        assertEquals("San Isidro took best dish this year.", dish.line)
        assertEquals("Mel's entry", dish.rows.first { it.home }.detail)
        assertEquals("+3 reputation", card.reputation)
        assertEquals("A plaque for you at the Hall of Fame: regional fair.", card.plaque)
        // Someone who didn't win reads no plaque line.
        val other = engine.fairResultsCard(fair, me.copy(id = "p9"), "Bagong Nayon", plaqueTonight = false)
        assertNull(other.plaque)
        assertNull(other.reputation)
    }

    @Test
    fun theCardComesAfterTheNightBeforeTheMorningCard() = runTest {
        val world = world()
        town(on = cool20, at = Clock.at(21, 0))
        game.update {
            val town = it.tunables.government.town
            it.copy(
                tunables = it.tunables.copy(
                    government = it.tunables.government.copy(
                        town = town.copy(fairAiScoreMin = 99, fairAiScoreMax = 99),
                    ),
                ),
            )
        }
        game.act(Action.Sleep)
        val card = assertNotNull(world.ui.fairResults)
        // CTL-1028: the engine judges four categories, and the card shows them all (CTL-1029).
        assertEquals(
            listOf("Best crop", "Best dish", "Prize animal", "Best stall"),
            card.categories.map { it.title },
        )
        assertTrue(card.categories.all { !it.won })
        assertTrue(card.categories[0].line.endsWith("took best crop this year."), card.categories[0].line)
        assertNotNull(world.ui.night)
        assertNotNull(world.ui.morning, "the morning card waits behind it")
        assertNull(world.ui.tip)
        world.onAction(WorldAction.DismissNight)
        assertNotNull(world.ui.fairResults)
        world.onAction(WorldAction.Moved(Tile(13, 3)))
        assertNull(world.ui.fairResults, "the first step puts the fair's card away")
        assertNotNull(world.ui.morning, "the morning card is last")
    }

    @Test
    fun okPutsTheCardAway() = runTest {
        val world = world()
        town(on = cool20, at = Clock.at(21, 0))
        game.act(Action.Sleep)
        world.onAction(WorldAction.DismissNight)
        assertNotNull(world.ui.fairResults)
        world.onAction(WorldAction.DismissFairResults)
        assertNull(world.ui.fairResults)
    }

    @Test
    fun theHallOfFamesFairRowIsANormalRow() = runTest {
        assertFalse(Plaque.REGIONAL_FAIR.comingLater)
        val row = engine.hallOfFameSheet(me, HallOfFameView()).rows.first { it.plaque == Plaque.REGIONAL_FAIR }
        assertFalse(row.comingLater)
        assertEquals("Nobody yet", row.status)
    }
}
