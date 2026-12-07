package com.creativegrpcx.cutetownlife.core.render

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The `.tmj` loader and the collision grid on the real maps in docs/design/maps. */
class TiledMapTest {
    private val dir = File(System.getProperty("mapsDir"))
    private val maps = dir.listFiles { f -> f.extension == "tmj" }!!
        .associate { it.nameWithoutExtension to TiledMap.parse(it.nameWithoutExtension, it.readText()) }
    private val village = maps.getValue("village-v1")

    @Test
    fun reads_the_village_layers() {
        assertEquals(64, village.width)
        assertEquals(48, village.height)
        assertEquals(16, village.tileWidth)
        assertEquals(1024, village.pixelWidth)
        assertEquals("Village v1", village.properties["name"])

        val ground = village.layers.single()
        assertEquals("ground", ground.name)
        assertEquals(64 * 48, ground.gids.size)
        assertFalse(ground.tall)

        val terrain = village.tilesets.single()
        assertEquals("farm-terrain", terrain.name)
        assertEquals(54, terrain.columns)
        assertEquals(setOf(714), terrain.blocked)

        // CTL-806 added Ramon's forge and the junkshop beside the jeep stop; CTL-808 the coop door and the pen gate;
        // CTL-810 the jobs board beside the Village Hall door.
        assertEquals(86, village.sprites.size)
        val hall = village.sprites.first { it.name == "Village Hall" }
        assertEquals("building/village-hall", hall.sprite)
        assertEquals(PixelRect(311, 54, 130, 106), hall.rect)
        assertEquals(160, hall.footY)
        assertEquals(73, village.collision.size)
        assertEquals(PixelRect(288, 160, 448, 192), village.places["Plaza"])
    }

    @Test
    fun reads_the_village_doors_and_spawns() {
        assertEquals(
            listOf("Your house", "Hardware Store", "Market", "Cooperative", "Eatery", "Village Hall"),
            village.doors.map { it.name },
        )
        val eatery = village.doors.single { it.name == "Eatery" }
        assertEquals("eatery" to "door", eatery.targetMap to eatery.targetSpawn)
        assertEquals(PixelPoint(400, 472), village.spawns["eatery-door"])
        val hall = village.doors.last()
        assertEquals("village-hall" to "door", hall.targetMap to hall.targetSpawn)
        assertEquals(PixelPoint(376, 168), village.spawns["hall-door"])
        val house = village.doors.first()
        assertEquals("house-1", house.targetMap)
        assertEquals("door", house.targetSpawn)
        assertEquals(PixelRect(80, 224, 16, 16), house.rect)
        assertEquals("house-2", house.properties["upgraded_map"])

        assertEquals(
            setOf(
                "player-start",
                "market-door",
                "house-door",
                "hardware-door",
                "coop-door",
                "eatery-door",
                "hall-door",
                "stop-door",
                // Where Grandma Pilar, Ramon and Joel stand (CTL-863, gen_villagers.py).
                "pilar",
                "ramon",
                "joel",
            ),
            village.spawns.keys,
        )
        assertEquals(PixelPoint(480, 264), village.spawns["pilar"])
        assertEquals(PixelPoint(88, 264), village.spawns["player-start"])
    }

    @Test
    fun reads_the_interiors_interactables() {
        val house = maps.getValue("house-1")
        assertEquals(listOf("ground", "walls"), house.layers.map { it.name })
        assertEquals("town-interior", house.tilesets.single().name)
        val bed = house.interactables.first { it.name == "bed" }
        assertEquals("sleep", bed.kind)
        assertEquals("interior/bed-metal", house.sprites.first { it.name == "bed" }.sprite)
        assertEquals("storage", house.interactables.first { it.name == "storage chest" }.kind)

        val counter = maps.getValue("market").interactables.single()
        assertEquals("shop", counter.kind)
        assertEquals("WHOLESALE_MARKET", counter.properties["shop"])
    }

    @Test
    fun the_village_hall_has_the_market_board_on_its_west_wall() {
        // CTL-823 (gen_board.py): the board is a `use: board` interactable, solid, read from the floor east of it.
        val hall = maps.getValue("village-hall")
        val board = hall.interactables.single { it.kind == "board" }
        assertEquals("Market board", board.name)
        assertEquals(PixelRect(16, 64, 16, 32), board.rect)
        val grid = CollisionGrid.of(hall)
        assertFalse(grid.isWalkable(Tile(1, 4)))
        assertFalse(grid.isWalkable(Tile(1, 5)))
        assertTrue(grid.isWalkable(Tile(2, 4)))
        assertTrue(grid.isWalkable(Tile(2, 5)))
    }

    @Test
    fun every_door_leads_to_a_map_and_spawn_that_exist() {
        for ((id, map) in maps) {
            for (door in map.doors) {
                val target = assertNotNull(maps[door.targetMap], "$id: ${door.name} -> ${door.targetMap}")
                assertTrue(door.targetSpawn in target.spawns, "$id: ${door.name} -> ${door.targetSpawn}")
            }
        }
    }

    @Test
    fun every_spawn_stands_on_a_walkable_tile() {
        for ((id, map) in maps) {
            val grid = CollisionGrid.of(map)
            for ((name, point) in map.spawns) {
                assertTrue(grid.isWalkable(map.tileAt(point)), "$id: spawn $name at $point")
            }
        }
    }

    @Test
    fun collision_matches_the_collision_layer_on_sampled_tiles() {
        val grid = CollisionGrid.of(village)
        // The Village Hall's footprint (311..441 x 112..160) covers these tiles' centres.
        assertFalse(grid.isWalkable(Tile(20, 7)))
        assertFalse(grid.isWalkable(Tile(19, 7)))
        // Above it, the roof is drawn but not solid: the player walks behind the building.
        assertTrue(grid.isWalkable(Tile(20, 5)))
        // The fountain's basin.
        assertFalse(grid.isWalkable(Tile(32, 16)))
        // Open ground: the player's start and the plaza.
        assertTrue(grid.isWalkable(Tile(5, 16)))
        assertTrue(grid.isWalkable(Tile(31, 15)))
        // Water: the terrain tile with the `blocked` property, no collision rectangle there.
        assertFalse(grid.isWalkable(Tile(48, 0)))
        // Off the map.
        assertFalse(grid.isWalkable(Tile(-1, 0)))
        assertFalse(grid.isWalkable(Tile(64, 0)))
    }

    @Test
    fun finds_doors_and_interactables_by_position() {
        val grid = CollisionGrid.of(village)
        assertEquals("Market", grid.doorAt(PixelPoint(510, 150))?.name)
        assertEquals("Village Hall", grid.doorAt(PixelPoint(376, 150))?.name)
        assertEquals("Your house", grid.doorAt(Tile(5, 14))?.name)
        assertNull(grid.doorAt(PixelPoint(88, 264)))

        val house = maps.getValue("house-1")
        val inside = CollisionGrid.of(house)
        assertEquals("sleep", inside.interactableAt(PixelPoint(100, 40))?.kind)
        assertEquals("village-v1", inside.doorAt(Tile(3, 6))?.targetMap)
        assertNull(inside.interactableAt(Tile(2, 4)))
    }
}
