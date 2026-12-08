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
        // CTL-870: the whole-water tile and every river / pond edge and corner tile (gen_water.py).
        assertEquals(setOf(648, 649, 650, 651, 652, 702, 704, 705, 706, 712, 713, 714, 756, 757, 758), terrain.blocked)

        // CTL-806 added Ramon's forge and the junkshop beside the jeep stop; CTL-808 the coop door and the pen gate;
        // CTL-810 the jobs board beside the Village Hall door.
        // CTL-868 the festival dressing: 16 bunting strings, 4 parols and the contest table (`festival`, shown on screen
        // only on a festival afternoon).
        // CTL-890 the food cart on the plaza (`festival`, `use: foodcart`).
        assertEquals(108, village.sprites.size)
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
                // The AI neighbours' spots (CTL-877, gen_neighbours.py).
                "nb-stall-1",
                "nb-stall-2",
                "nb-stall-3",
                "nb-stall-4",
                "nb-farm",
                "nb-animals",
                "nb-jobs",
                "nb-pond",
                "nb-river",
                "nb-pier",
                "nb-home-1",
                "nb-home-2",
                "nb-home-3",
                "nb-home-4",
                // CTL-878: the villagers' homes (docs/design/tools/gen_schedules.py).
                "home-pilar",
                "home-teddy",
                "home-rudy",
                "home-carmen",
                "home-mel",
                "home-ramon",
                "home-joel",
                // CTL-897: the six romance candidates' homes and posts (gen_schedules.py).
                "home-dante",
                "home-ivy",
                "home-paolo",
                "home-celine",
                "home-raf",
                "home-mika",
                "dante",
                "ivy",
                "celine",
                "library",
                "bridge",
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

    /** Whether any layer of the village shows a water tile at [tile] (the tileset's `blocked` ids). */
    private fun isWater(tile: Tile): Boolean = village.layers.any { layer ->
        val gid = layer.gid(tile.x, tile.y)
        val set = village.tilesetOf(gid)
        set != null && (gid - set.firstGid) in set.blocked
    }

    private fun onWalkway(tile: Tile): Boolean {
        val centre = PixelPoint(tile.x * 16 + 8, tile.y * 16 + 8)
        return village.walkways.any { centre in it.rect }
    }

    @Test
    fun ctl870_every_water_tile_blocks_unless_a_bridge_or_pier_holds_it() {
        val grid = CollisionGrid.of(village)
        var water = 0
        for (y in 0 until village.height) {
            for (x in 0 until village.width) {
                val tile = Tile(x, y)
                if (!isWater(tile)) continue
                water++
                assertEquals(onWalkway(tile), grid.isWalkable(tile), "water at $tile")
            }
        }
        // The river (6 columns x 48 rows) and the pond (10 x 11) with their edges.
        assertEquals(6 * 48 + 10 * 11, water)
    }

    @Test
    fun ctl870_the_river_blocks_from_both_banks_and_the_pond_from_every_side() {
        val grid = CollisionGrid.of(village)
        // The river: columns 47..52 are water (edges included), 46 and 53 the banks. Off the bridge's rows, every
        // step from a bank into the river is refused.
        for (y in listOf(0, 10, 20, 29, 33, 38, 47)) {
            assertTrue(grid.isWalkable(Tile(46, y)), "west bank row $y")
            assertTrue(grid.isWalkable(Tile(53, y)), "east bank row $y")
            assertFalse(grid.isWalkable(Tile(47, y)), "into the river from the west, row $y")
            assertFalse(grid.isWalkable(Tile(52, y)), "into the river from the east, row $y")
            for (x in 48..51) assertFalse(grid.isWalkable(Tile(x, y)), "river at ($x, $y)")
        }
        // The pond: columns 54..63, rows 36..46 (with its edges). From the north (row 35), the south (row 47) and
        // the west (column 53), off the dock.
        for (x in 54..63) {
            assertTrue(grid.isWalkable(Tile(x, 35)), "north bank ($x, 35)")
            assertFalse(grid.isWalkable(Tile(x, 36)), "into the pond from the north at column $x")
            if (x !in 58..59) {
                assertTrue(grid.isWalkable(Tile(x, 47)), "south bank ($x, 47)")
                assertFalse(grid.isWalkable(Tile(x, 46)), "into the pond from the south at column $x")
            }
        }
        for (y in 36..46) {
            assertTrue(grid.isWalkable(Tile(53, y)), "west bank (53, $y)")
            assertFalse(grid.isWalkable(Tile(54, y)), "into the pond from the west at row $y")
        }
    }

    @Test
    fun ctl870_every_bridge_has_a_walkable_path_across_and_the_dock_from_the_bank() {
        val grid = CollisionGrid.of(village)
        assertEquals(
            listOf("Bridge" to "bridge", "Fishing dock" to "pier"),
            village.walkways.map { it.name to it.kind },
        )
        for (way in village.walkways) {
            val first = village.tileAt(PixelPoint(way.rect.x, way.rect.y))
            val last = village.tileAt(PixelPoint(way.rect.right - 1, way.rect.bottom - 1))
            val inside = (first.y..last.y).flatMap { y -> (first.x..last.x).map { Tile(it, y) } }.toSet()
            inside.forEach { assertTrue(grid.isWalkable(it), "${way.name}: $it") }
            val midRow = (first.y + last.y) / 2
            val midCol = (first.x + last.x) / 2
            val (from, to) = if (way.kind == "bridge") {
                // Across, bank to bank along its long side.
                if (way.rect.w >= way.rect.h) {
                    Tile(first.x - 1, midRow) to Tile(last.x + 1, midRow)
                } else {
                    Tile(midCol, first.y - 1) to Tile(midCol, last.y + 1)
                }
            } else {
                // A pier: from the bank below its foot to its far end.
                Tile(midCol, last.y + 1) to Tile(midCol, first.y)
            }
            assertTrue(grid.isWalkable(from), "${way.name}: start $from")
            assertTrue(grid.isWalkable(to), "${way.name}: end $to")
            // Only the walkway's own tiles between the two ends: the crossing doesn't go round anything.
            assertTrue(reachable(grid, from, to, inside + from + to), "${way.name}: $from -> $to")
            // And no walkway sits on a building or a prop's collider.
            assertTrue(village.collision.none { it.intersects(way.rect) }, "${way.name} under a collider")
        }
    }

    @Test
    fun ctl870_the_bridge_and_the_dock_draw_under_the_player() {
        val flat = village.sprites.filter { it.onGround }.map { it.sprite }
        assertEquals(listOf("prop/bridge", "prop/dock"), flat)
    }

    /** A breadth-first walk on [grid] in 4 directions, only over [allowed] tiles. */
    private fun reachable(grid: CollisionGrid, from: Tile, to: Tile, allowed: Set<Tile>): Boolean {
        val seen = mutableSetOf(from)
        val queue = ArrayDeque(listOf(from))
        while (queue.isNotEmpty()) {
            val t = queue.removeFirst()
            if (t == to) return true
            for ((dx, dy) in listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)) {
                val n = Tile(t.x + dx, t.y + dy)
                if (n in allowed && grid.isWalkable(n) && seen.add(n)) queue.addLast(n)
            }
        }
        return false
    }
}

/** CTL-909: a map saved by the studio's Tiled project, where a class names an object's use or a layer's kind. */
class StudioClassesTest {
    private val map = TiledMap.parse(
        "studio",
        """
        {"width": 2, "height": 1, "tilewidth": 16, "tileheight": 16,
         "tilesets": [],
         "layers": [
          {"type": "tilelayer", "name": "trees", "class": "tall", "width": 2, "height": 1, "data": [0, 0]},
          {"type": "tilelayer", "name": "ground", "width": 2, "height": 1, "data": [0, 0]},
          {"type": "objectgroup", "name": "objects", "objects": [
           {"id": 1, "name": "Plot 3", "type": "plot", "x": 0, "y": 0, "width": 16, "height": 16,
            "properties": [{"name": "plot", "type": "int", "value": 3}]},
           {"id": 2, "name": "Tree", "type": "sprite", "x": 16, "y": 0, "width": 16, "height": 16,
            "properties": [{"name": "sprite", "type": "string", "value": "tree/a"}]},
           {"id": 3, "name": "Pond", "type": "fish", "x": 0, "y": 0, "width": 16, "height": 16,
            "properties": [{"name": "use", "type": "string", "value": "traps"}]},
           {"id": 4, "name": "Bench", "x": 0, "y": 0, "width": 16, "height": 16}
          ]}
         ]}
        """.trimIndent(),
    )

    @Test
    fun an_object_class_is_its_use_unless_a_use_property_says_otherwise() {
        assertEquals(listOf("plot", "traps"), map.interactables.map { it.kind })
        assertEquals("3", map.interactables.first().properties["plot"])
    }

    @Test
    fun a_sprite_object_without_a_use_is_only_drawn() {
        assertEquals(listOf("tree/a"), map.sprites.map { it.sprite })
        assertTrue(map.interactables.none { it.name == "Tree" || it.name == "Bench" })
    }

    @Test
    fun a_layer_of_class_tall_is_tall() {
        assertEquals(listOf(true, false), map.layers.map { it.tall })
    }
}
