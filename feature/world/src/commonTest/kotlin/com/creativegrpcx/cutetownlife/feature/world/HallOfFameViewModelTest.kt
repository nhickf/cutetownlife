package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.CollectionSet
import com.creativegrpcx.cutetownlife.core.sim.Plaque
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.ui.dayLabel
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

/** The Hall of Fame on screen (CTL-949, D-1201): the wall's verb, its sheet and tabs, the rows, Back and the morning line. */
@OptIn(ExperimentalCoroutinesApi::class)
class HallOfFameViewModelTest {
    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun reset() = Dispatchers.resetMain()

    private val fake = FakeGameRepository()

    @BeforeTest
    fun openTheSlot() = runTest {
        fake.open(1)
        fake.update { s -> s.copy(players = s.players.map { if (it.human) it.copy(strayAnswered = true) else it }) }
    }

    private fun TestScope.world(): WorldViewModel {
        val viewModel = WorldViewModel(slot = 1, game = fake, resources = WithTheHall)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        return viewModel
    }

    private val WorldViewModel.ui get() = state.value
    private val engine get() = fake.game.value!!.state

    private fun human(change: (Player) -> Player) {
        fake.update { s -> s.copy(players = s.players.map { if (it.human) change(it) else it }) }
    }

    /** Mara, an AI neighbour, holds EVERY_FISH since day 40; you hold GOLD_CROPS since day 12. */
    private fun hang() {
        var first = true
        fake.update { s ->
            s.copy(
                players = s.players.map {
                    when {
                        it.human -> it.copy(plaques = mapOf(Plaque.GOLD_CROPS to 12))

                        first -> {
                            first = false
                            it.copy(name = "Mara", plaques = mapOf(Plaque.EVERY_FISH to 40, Plaque.GOLD_CROPS to 30))
                        }

                        else -> it
                    }
                },
            )
        }
    }

    private fun WorldViewModel.openHall(): HallOfFameUi {
        onAction(WorldAction.Moved(BY_THE_WALL))
        onAction(WorldAction.Use)
        return assertNotNull(ui.hallOfFame)
    }

    @Test
    fun theWallIsDrawnAsASpriteWhileItIsAPlaceholder() = runTest {
        val world = world()
        val map: TiledMap = assertNotNull(world.ui.map)
        assertEquals(1, map.sprites.count { it.sprite == HALL_OF_FAME_SPRITE })
    }

    @Test
    fun theVerbAtTheWallIsReadAndOpensTheSheet() = runTest {
        val world = world()
        world.onAction(WorldAction.Moved(BY_THE_WALL))
        assertEquals(Verb.Read, world.ui.inReach?.verb)
        assertEquals("Read", world.ui.inReach?.verb?.label)
        assertNull(world.ui.hallOfFame)
        val sheet = world.openHall()
        assertEquals(HallTab.Everyone, sheet.tab)
        assertEquals(Plaque.entries, sheet.rows.map { it.plaque })
        assertTrue(world.ui.sheetOpen)
    }

    @Test
    fun theRealVillageMapHoldsOneHallPlaceholder() = runTest {
        val text =
            java.io.File("../../docs/design/maps/village-v1.tmj").takeIf { it.exists() }?.readText() ?: return@runTest
        val map = TiledMap.parse("village-v1", text)
        val hall = map.interactables.single { it.kind == HALL_OF_FAME }
        assertEquals("true", hall.properties["placeholder"])
        assertEquals(48, hall.rect.w)
        assertEquals(32, hall.rect.h)
        assertFalse(hall.properties.containsKey("festival"))
        assertEquals(1, map.withFestival(null).sprites.count { it.sprite == HALL_OF_FAME_SPRITE })
    }

    @Test
    fun everyoneListsEveryHolderAndDimsTheRest() = runTest {
        hang()
        val world = world()
        val sheet = world.openHall()
        val crops = sheet.rows.first { it.plaque == Plaque.GOLD_CROPS }
        assertTrue(crops.held)
        assertEquals("You · ${GameDate(12).dayLabel}, year 1 · +1 more", crops.status)
        val fish = sheet.rows.first { it.plaque == Plaque.EVERY_FISH }
        assertTrue(fish.held)
        assertTrue(fish.status.startsWith("Mara · "), fish.status)
        val gold = sheet.rows.first { it.plaque == Plaque.GOLD_FISH }
        assertFalse(gold.held)
        assertEquals(NOBODY_YET, gold.status)
    }

    @Test
    fun theComingLaterIsDimmed() = runTest {
        val sheet = world().openHall()
        val later = sheet.rows.filter { it.comingLater }
        assertEquals(listOf(Plaque.COMPLETE_MUSEUM), later.map { it.plaque })
        assertTrue(later.all { !it.held && it.status == "Coming later" })
        assertEquals(8, sheet.rows.count { !it.comingLater })
        // CTL-998: the regional fair is a normal row now.
        val fair = sheet.rows.first { it.plaque == Plaque.REGIONAL_FAIR }
        assertEquals("Win at the regional fair", fair.earnedBy)
        assertEquals(NOBODY_YET, fair.status)
        // CTL-994: the Tycoon is a normal row now.
        val tycoon = sheet.rows.first { it.plaque == Plaque.TYCOON }
        assertEquals("Net worth ₱1,000,000", tycoon.earnedBy)
        assertEquals(NOBODY_YET, tycoon.status)
    }

    @Test
    fun theYoursTabShowsOnlyYourDays() = runTest {
        hang()
        val world = world()
        world.openHall()
        world.onAction(WorldAction.SelectHallTab(HallTab.Yours))
        val sheet = assertNotNull(world.ui.hallOfFame)
        assertEquals(HallTab.Yours, sheet.tab)
        val crops = sheet.rows.first { it.plaque == Plaque.GOLD_CROPS }
        assertTrue(crops.held)
        assertTrue(crops.status.startsWith("You · "), crops.status)
        val fish = sheet.rows.first { it.plaque == Plaque.EVERY_FISH }
        assertFalse(fish.held)
        assertEquals(NOT_YET, fish.status)
        assertEquals(NOT_YET, sheet.rows.last().status)
        assertEquals("Coming later", sheet.rows.first { it.plaque == Plaque.COMPLETE_MUSEUM }.status)
    }

    @Test
    fun aTapOnARowShowsEveryHolderAndBackGoesToTheListThenCloses() = runTest {
        hang()
        val world = world()
        world.openHall()
        world.onAction(WorldAction.SelectPlaque(Plaque.GOLD_CROPS))
        val open = assertNotNull(world.ui.hallOfFame?.open)
        assertEquals(2, open.lines.size)
        assertTrue(open.lines.first().startsWith("You · "), "earliest first: ${open.lines}")
        assertTrue(open.lines.last().startsWith("Mara · "), open.lines.toString())

        world.onAction(WorldAction.Back)
        assertNotNull(world.ui.hallOfFame, "the list first")
        assertNull(world.ui.hallOfFame?.open)
        world.onAction(WorldAction.Back)
        assertNull(world.ui.hallOfFame, "then it closes")
    }

    @Test
    fun anUnheldAndAComingLaterPlaqueOpenWithAWord() = runTest {
        val world = world()
        world.openHall()
        world.onAction(WorldAction.SelectPlaque(Plaque.GOLD_FISH))
        assertEquals(listOf(NOBODY_YET), world.ui.hallOfFame?.open?.lines)
        world.onAction(WorldAction.SelectPlaque(Plaque.COMPLETE_MUSEUM))
        assertEquals(listOf("Coming later"), world.ui.hallOfFame?.open?.lines)
        world.onAction(WorldAction.CloseSheet)
        assertNull(world.ui.hallOfFame)
    }

    @Test
    fun theMorningAfterAPlaqueIsEarnedSaysSoFirst() = runTest {
        human { it.copy(setsComplete = mapOf(CollectionSet.FISH to 1)) }
        val world = world()
        fake.act(Action.Sleep)
        assertEquals(
            "A plaque for you at the Hall of Fame: every fish caught.",
            world.ui.morning?.today?.first(),
        )
        assertTrue(world.ui.morning!!.today.size <= MORNING_LINES)
        assertTrue(Plaque.EVERY_FISH in engine.players.first { it.human }.plaques)
    }

    /** [TestMaps] with the Hall of Fame's placeholder (as on the real village map) at tiles (0..2, 1..2). */
    private object WithTheHall : WorldResources {
        private const val HALL = """{"id":98,"name":"Hall of Fame","type":"halloffame","x":0,"y":16,"width":48,
            "height":32,"properties":[{"name":"use","type":"string","value":"halloffame"},
            {"name":"placeholder","type":"bool","value":true}]}"""

        override suspend fun read(path: String): ByteArray {
            val bytes = TestMaps.read(path)
            if (!path.endsWith("village-v1.tmj")) return bytes
            val objects = """"name":"objects","objects":["""
            return bytes.decodeToString().replace(objects, objects + HALL + ",").encodeToByteArray()
        }
    }

    private companion object {
        /** The wall at tiles (0..2, 1..2): stand on (3, 2) beside it. */
        val BY_THE_WALL = Tile(3, 2)
    }
}
