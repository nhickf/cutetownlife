package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.render.PixelRect
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.Action
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Rank
import com.creativegrpcx.cutetownlife.core.sim.Upgrade
import com.creativegrpcx.cutetownlife.core.testing.FakeGameRepository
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

/** CTL-828 (D-804): the Hardware Store's House tab, the morning line and the house that grows. */
@OptIn(ExperimentalCoroutinesApi::class)
class HouseViewModelTest {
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
    private val player get() = game.game.value!!.player
    private val engine get() = game.game.value!!.state

    private fun human(change: (Player) -> Player) =
        game.update { s -> s.copy(players = s.players.map { if (it.human) change(it) else it }) }

    /** Opens the Hardware Store's House tab at 08:00. */
    private suspend fun WorldViewModel.houseTab(): List<StoreRow> {
        game.act(Action.Wait(3 * 60 - player.clock.minutes))
        onAction(WorldAction.Moved(STORE_DOOR))
        onAction(WorldAction.Use)
        onAction(WorldAction.Shop)
        onAction(WorldAction.ChooseStoreTab(StoreTab.House))
        return assertNotNull(ui.store).rows
    }

    @Test
    fun withNoUpgradeUpgradeTwoNeedsUpgradeOne() = runTest {
        human { it.copy(cash = 200_000) }
        val rows = world().houseTab()

        assertEquals(
            listOf(StoreItem.Buy(Upgrade.HOUSE_UPGRADE_1), StoreItem.Buy(Upgrade.HOUSE_UPGRADE_2), StoreItem.Mansion),
            rows.map { it.item },
        )
        val (one, two, mansion) = rows
        assertEquals("Buy · ${pesos(engine.tunables.houseUpgrade1Price)}", one.action)
        assertTrue(one.enabled)
        assertEquals("House upgrade 2", two.name)
        assertEquals("+10 more max stamina, one big room", two.line)
        assertEquals(pesos(80_000), two.price)
        assertEquals("Needs upgrade 1", two.action)
        assertFalse(two.enabled)
        assertEquals("Later", mansion.action)
        assertFalse(mansion.enabled)
    }

    @Test
    fun withUpgradeOneOwnedUpgradeTwoIsForSale() = runTest {
        human { it.copy(cash = 200_000, houseUpgrade1 = true) }
        val world = world()
        val (one, two, mansion) = world.houseTab()

        assertEquals("Owned", one.action)
        assertFalse(one.enabled)
        assertNull(one.note)
        assertEquals("Buy · ₱80,000", two.action)
        assertTrue(two.enabled)
        assertEquals("Land tax +${pesos(800)} a season. Builders finish overnight.", two.note)
        assertEquals("Later", mansion.action)

        world.onAction(WorldAction.BuyAtStore(StoreItem.Buy(Upgrade.HOUSE_UPGRADE_2)))

        assertTrue(player.houseUpgrade2)
        assertEquals(200_000 - 80_000L, player.cash)
        assertEquals(120, world.ui.hud?.maxStamina)
        val after = assertNotNull(world.ui.store).rows
        assertEquals(listOf("Owned", "Owned", "Later"), after.map { it.action })
        assertTrue(after.none { it.enabled })
    }

    @Test
    fun shortOfCashUpgradeTwoSaysHowMuchMore() = runTest {
        human { it.copy(cash = 30_000, houseUpgrade1 = true) }
        val two = world().houseTab()[1]

        assertEquals("Need ${pesos(80_000 - 30_000)} more", two.action)
        assertFalse(two.enabled)
    }

    @Test
    fun theMorningAfterAnUpgradeSaysTheBuildersFinished() = runTest {
        // Already known at the market (CTL-994), so the rich fixture's first night has no rank line.
        human { it.copy(cash = 200_000, houseUpgrade1 = true, rank = Rank.KNOWN_AT_MARKET) }
        val world = world()
        world.houseTab()
        world.onAction(WorldAction.BuyAtStore(StoreItem.Buy(Upgrade.HOUSE_UPGRADE_2)))
        game.act(Action.Sleep)

        assertEquals(HOUSE_BUILT_LINE, world.ui.morning?.today?.first())
        assertEquals("The builders finished overnight. Your house is bigger now.", HOUSE_BUILT_LINE)
        assertEquals("house-3", world.ui.map?.id, "you wake in the bigger house")

        // The next night has nothing new to build.
        game.act(Action.Sleep)
        assertTrue(world.ui.morning?.today.orEmpty().none { it == HOUSE_BUILT_LINE })
    }

    @Test
    fun upgradeOneGetsTheMorningLineToo() = runTest {
        human { it.copy(cash = 200_000, rank = Rank.KNOWN_AT_MARKET) }
        val world = world()
        world.houseTab()
        world.onAction(WorldAction.BuyAtStore(StoreItem.Buy(Upgrade.HOUSE_UPGRADE_1)))
        game.act(Action.Sleep)

        assertEquals(HOUSE_BUILT_LINE, world.ui.morning?.today?.first())
        assertEquals("house-2", world.ui.map?.id)
    }

    @Test
    fun theHouseDoorLeadsToHouseThreeAfterUpgradeTwo() = runTest {
        human { it.copy(houseUpgrade1 = true, houseUpgrade2 = true) }
        val world = world()
        world.onAction(WorldAction.Moved(HOUSE_DOOR))

        assertEquals("house-3", world.ui.map?.id)
    }

    @Test
    fun anUpgradeBoughtTodayShowsFromTomorrow() = runTest {
        human { it.copy(cash = 200_000, rank = Rank.KNOWN_AT_MARKET) }
        val world = world()
        world.houseTab()
        world.onAction(WorldAction.BuyAtStore(StoreItem.Buy(Upgrade.HOUSE_UPGRADE_1)))
        world.onAction(WorldAction.Moved(ROOM_DOOR))
        assertEquals("village-v1", world.ui.map?.id)
        world.onAction(WorldAction.Moved(HOUSE_DOOR))

        assertEquals("house-1", world.ui.map?.id, "the builders finish overnight")
    }

    @Test
    fun theVillageHouseGrowsInPlace() {
        val village = TiledMap.parse("village-v1", VILLAGE_WITH_HOUSE)
        assertEquals(village, village.withHouse(0))

        val one = village.withHouse(1)
        assertEquals("house/player-2", one.sprites.single().sprite)
        assertEquals(PixelRect(52, 167, 71, 73), one.sprites.single().rect)
        assertEquals(PixelRect(52, 204, 71, 36), one.collision.first())
        assertEquals(PixelRect(0, 0, 16, 16), one.collision.last(), "other colliders stay")
        assertEquals("house-2", one.doors.single().targetMap)
        assertEquals(80, one.doors.single().rect.x)

        val two = village.withHouse(2)
        assertEquals("house/player-3", two.sprites.single().sprite)
        assertEquals(PixelRect(40, 167, 94, 73), two.sprites.single().rect)
        assertEquals(PixelRect(40, 204, 94, 36), two.collision.first())
        assertEquals("house-3", two.doors.single().targetMap)
        assertEquals(68, two.doors.single().rect.x, "house-3's door sits left of centre")
        assertEquals(224, two.doors.single().rect.y)
    }

    @Test
    fun aHouseBuiltFromPiecesStillOpensOnTheBiggerInterior() {
        // CTL-914: the studio's village has no house sprite; the door still follows the ladder.
        val village = TiledMap.parse("village-v1", VILLAGE_WITH_HOUSE)
        val pieces = TiledMap(
            id = village.id,
            width = village.width,
            height = village.height,
            tileWidth = village.tileWidth,
            tileHeight = village.tileHeight,
            properties = village.properties,
            tilesets = village.tilesets,
            layers = village.layers,
            sprites = emptyList(),
            collision = village.collision,
            doors = village.doors,
            interactables = village.interactables,
            spawns = village.spawns,
            places = village.places,
            walkways = village.walkways,
        )
        assertEquals("house-2", pieces.withHouse(1).doors.single().targetMap)
        assertEquals(village.collision, pieces.withHouse(1).collision)
        assertEquals("house-3", pieces.withHouse(2).doors.single().targetMap)
    }

    @Test
    fun theHomeMapClimbsTheLadder() {
        assertEquals(listOf("house-1", "house-2", "house-3"), (0..2).map(::homeMapOf))
    }

    private companion object {
        val STORE_DOOR = Tile(4, 0)
        val ROOM_DOOR = Tile(2, 5)
        val HOUSE_DOOR = Tile(6, 2)

        /** The village's house as gen_village.py writes it: the sprite, its collider and its door. */
        val VILLAGE_WITH_HOUSE = """
            {"width":20,"height":20,"tilewidth":16,"tileheight":16,"tilesets":[],"layers":[
              {"type":"objectgroup","name":"objects","objects":[
                {"id":18,"name":"Your house","type":"sprite","x":56,"y":167,"width":63,"height":73,"properties":[
                  {"name":"sprite","type":"string","value":"house/player"},
                  {"name":"upgraded_sprite","type":"string","value":"house/player-2"},
                  {"name":"upgraded_sprite_2","type":"string","value":"house/player-3"}]}]},
              {"type":"objectgroup","name":"collision","objects":[
                {"id":19,"name":"Your house","x":56,"y":204,"width":63,"height":36},
                {"id":20,"name":"Rock","x":0,"y":0,"width":16,"height":16}]},
              {"type":"objectgroup","name":"doors","objects":[
                {"id":177,"name":"Your house","type":"door","x":80,"y":224,"width":16,"height":16,"properties":[
                  {"name":"target_map","type":"string","value":"house-1"},
                  {"name":"target_spawn","type":"string","value":"door"},
                  {"name":"upgraded_map","type":"string","value":"house-2"},
                  {"name":"upgraded_map_2","type":"string","value":"house-3"},
                  {"name":"upgraded_door_x_2","type":"int","value":68}]}]}
            ]}
        """.trimIndent()
    }
}
