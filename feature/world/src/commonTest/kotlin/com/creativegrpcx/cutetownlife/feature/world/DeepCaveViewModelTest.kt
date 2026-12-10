package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.data.NewGame
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.BookEntry
import com.creativegrpcx.cutetownlife.core.sim.Outcome
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Quality
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.TownProject
import com.creativegrpcx.cutetownlife.core.sim.build
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import com.creativegrpcx.cutetownlife.core.sim.caveFloor
import com.creativegrpcx.cutetownlife.core.sim.shopPrice
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
import com.creativegrpcx.cutetownlife.core.ui.pesos
import kotlin.math.floor
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/** The deep cave on screen (CTL-964): elevators to 40, the deep floors, the bottom, the forge and junkshop rows. */
@OptIn(ExperimentalCoroutinesApi::class)
class DeepCaveViewModelTest {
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
    fun aNewWorker() = runTest {
        fake.newGame(1, NewGame(role = Role.WORKER))
        fake.update { it.build(TownProject.QUARRY_ROAD) }
        human { it.copy(stamina = 500, mining = it.mining.copy(pass = true, elevator = 40)) }
        game.act(Action.Wait(Clock.at(6, 0).minutes - player.clock.minutes))
        game.sent.clear()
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

    private fun WorldViewModel.toTheCaveMouth() {
        onAction(WorldAction.Moved(Tile(13, 4)))
        onAction(WorldAction.Use)
        onAction(WorldAction.Travel(walk = false))
        assertEquals("quarry", ui.map?.id)
        onAction(WorldAction.Moved(Tile(6, 6)))
        assertEquals(Verb.Cave, ui.inReach?.verb)
    }

    private fun WorldViewModel.enter(floor: Int) {
        toTheCaveMouth()
        onAction(WorldAction.Use)
        assertNotNull(ui.caveMouth)
        onAction(WorldAction.EnterCave(floor))
        assertEquals(floor, player.mining.floor)
    }

    @Test
    fun theCaveMouthListsEveryElevatorToFortyInTwoRows() = runTest {
        val world = world()
        world.toTheCaveMouth()
        world.onAction(WorldAction.Use)
        val sheet = assertNotNull(world.ui.caveMouth)
        assertEquals(listOf(1, 5, 10, 15, 20, 25, 30, 35, 40), sheet.floors)
        assertEquals("Floors 1–40. Closed on typhoon days.", sheet.note)
        assertEquals(
            listOf(listOf(1, 5, 10, 15, 20), listOf(25, 30, 35, 40)),
            caveFloorRows(sheet.floors),
        )
        world.onAction(WorldAction.EnterCave(40))
        assertEquals(Action.EnterCave(40), game.sent.last())
        assertEquals(40, player.mining.floor)
    }

    @Test
    fun floorThirtyThreeIsDeepWithItsChip() = runTest {
        human { it.copy(mining = it.mining.copy(elevator = 30)) }
        val world = world()
        world.enter(30)
        // Walk the ladder down by hand: the engine's state put on floor 33.
        human { it.copy(mining = it.mining.copy(floor = 33)) }
        val cave = assertNotNull(world.ui.cave)
        val rocks = engine.caveFloor(player.id, 33).size
        assertEquals("Floor 33 · $rocks rocks left", cave.chip)
        assertTrue(cave.deep)
        assertFalse(cave.deepest)
    }

    @Test
    fun aShallowFloorIsNotDeep() = runTest {
        val world = world()
        world.enter(20)
        assertFalse(assertNotNull(world.ui.cave).deep)
    }

    @Test
    fun theBottomFloorNeverShowsALadderAndSaysBottom() = runTest {
        val world = world()
        world.enter(40)
        val rocks = engine.caveFloor(player.id, 40)
        human { it.copy(mining = it.mining.copy(rocksBroken = mapOf(40 to rocks.size))) }
        val cave = assertNotNull(world.ui.cave)
        assertEquals("Floor 40 · 0 rocks left · Bottom", cave.chip)
        assertTrue(cave.deepest)
        assertFalse(cave.ladderFound)
        assertTrue(cave.rocks.none { it.ladder })
        assertEquals(Verb.Break, world.ui.inReach?.verb)
        assertEquals("No rocks", world.ui.inReach?.blocked?.label)
        assertEquals("This floor is done, and it is the deepest.", world.ui.inReach?.blocked?.detail)
    }

    @Test
    fun theForgeSmeltsGoldOre() = runTest {
        human {
            it.copy(
                clock = Clock.at(9, 0),
                inventory = it.inventory.add(ItemIds.GOLD_ORE, 8, engine.date).add(ItemIds.COAL, 3, engine.date),
                cash = 10_000,
            )
        }
        val sheet = engine.smeltSheet(player)
        val row = sheet.rows.single()
        assertEquals(ItemIds.GOLD_ORE, row.oreId)
        assertEquals("Gold ore 8 → 2 bars", row.line)
        assertEquals(2, row.bars)
        assertTrue(row.enabled)
    }

    @Test
    fun theForgeAsksForGoldOreToo() = runTest {
        assertEquals(
            "Bring copper, iron, silver or gold ore from the cave. Leftover ore stays in your bag.",
            engine.smeltSheet(player).empty,
        )
    }

    @Test
    fun theJunkshopBuysTheDeepFindsAtTheEnginesPrice() = runTest {
        val deep = listOf(ItemIds.GOLD_ORE, ItemIds.JADE, ItemIds.SHELL_FOSSIL, ItemIds.FERN_FOSSIL)
        human {
            it.copy(
                clock = Clock.at(9, 0),
                inventory = deep.fold(it.inventory) { inv, id -> inv.add(id, 2, engine.date) },
            )
        }
        val sheet = engine.junkshopSheet(player)
        assertEquals(deep, sheet.rows.map { it.itemId })
        sheet.rows.forEach { row ->
            val unit = floor(engine.tunables.shopPrice(row.itemId) + 0.5).toLong()
            val total = floor(engine.tunables.shopPrice(row.itemId) * 2 + 0.5).toLong()
            assertEquals("${pesos(unit)}/pc", row.price)
            assertEquals("Sell all · ${pesos(total)}", row.button)
            assertTrue(row.enabled)
        }
    }

    @Test
    fun theJewelerPointsAtTheDeepFloorsOnceReached() = runTest {
        human { it.copy(mining = it.mining.copy(elevator = 20)) }
        val before = engine.jewelerSheet(player, JewelerView())
        assertEquals(JEWELER_RINGS_NOTE, before.note)
        assertFalse(engine.reachedDeepFloors(player))

        human { it.copy(book = mapOf(ItemIds.JADE to BookEntry(1, Quality.NORMAL, 1L))) }
        assertTrue(engine.reachedDeepFloors(player))
        val rings = engine.jewelerSheet(player, JewelerView())
        assertEquals("Gems and gold come from floors 21–40 too.", rings.note)
        val gems = engine.jewelerSheet(player, JewelerView(tab = JewelerTab.Gems))
        assertEquals("Gems and gold come from floors 21–40 too.", gems.note)
    }

    @Test
    fun beingOnADeepFloorCountsAsReached() = runTest {
        human { it.copy(mining = it.mining.copy(elevator = 20, floor = 21)) }
        assertTrue(engine.reachedDeepFloors(player))
        human { it.copy(mining = it.mining.copy(floor = null, elevator = 25)) }
        assertTrue(engine.reachedDeepFloors(player))
    }
}
