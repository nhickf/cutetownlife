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
        // CTL-914: village-v1 is drawn in the map studio, so this checks what the game reads, not where the art sits.
        assertEquals(64, village.width)
        assertEquals(48, village.height)
        assertEquals(16, village.tileWidth)
        assertEquals(1024, village.pixelWidth)
        assertEquals("Village v1", village.properties["name"])

        // The studio lets her reorder layers (CTL-914): ground first, the six art layers, only `tall` walk-behind.
        assertEquals("ground", village.layers.first().name)
        assertEquals(
            setOf("ground", "decor", "paths", "edges", "hills", "tall"),
            village.layers.map {
                it.name
            }.toSet(),
        )
        assertEquals(listOf("tall"), village.layers.filter { it.tall }.map { it.name })
        village.layers.forEach { assertEquals(64 * 48, it.gids.size) }

        val terrain = village.tilesets.first()
        assertEquals("farm-terrain", terrain.name)
        assertEquals(54, terrain.columns)
        // CTL-870: the whole-water tile and every river / pond edge and corner tile (gen_water.py).
        assertEquals(setOf(648, 649, 650, 651, 652, 702, 704, 705, 706, 712, 713, 714, 756, 757, 758), terrain.blocked)
        // Every tile any layer uses comes from one of the map's tilesets.
        for (layer in village.layers) {
            for (gid in layer.gids) if (gid != 0) assertNotNull(village.tilesetOf(gid), "${layer.name}: gid $gid")
        }

        // The festival dressing (CTL-868) and the food cart (CTL-890) are still sprites the festival can hide.
        assertTrue(village.sprites.any { it.properties["festival"] == "bunting" })
        assertTrue(village.sprites.any { it.properties["use"] == "foodcart" })
        assertTrue(village.collision.isNotEmpty())
        assertTrue("Plaza" in village.places)
    }

    @Test
    fun reads_the_village_doors_and_spawns() {
        assertEquals(
            listOf("Your house", "Hardware Store", "Market", "Cooperative", "Eatery", "Village Hall"),
            village.doors.map { it.name },
        )
        val eatery = village.doors.single { it.name == "Eatery" }
        assertEquals("eatery" to "door", eatery.targetMap to eatery.targetSpawn)
        val hall = village.doors.last()
        assertEquals("village-hall" to "door", hall.targetMap to hall.targetSpawn)
        val house = village.doors.first()
        assertEquals("house-1", house.targetMap)
        assertEquals("door", house.targetSpawn)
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
                // CTL-922: the last seven's posts and homes, placeholders for Nhick to place
                "lita",
                "tomas",
                "joy",
                "home-rosa",
                "home-ben",
                "home-lita",
                "home-tomas",
                "home-iris",
                "home-joy",
                "home-nora",
            ),
            village.spawns.keys,
        )
        // Each village door has its own spawn just outside it, on a walkable tile next to the door's tile.
        val grid = CollisionGrid.of(village)
        val outside = mapOf(
            "Your house" to "house-door",
            "Hardware Store" to "hardware-door",
            "Market" to "market-door",
            "Cooperative" to "coop-door",
            "Eatery" to "eatery-door",
            "Village Hall" to "hall-door",
        )
        for ((door, spawn) in outside) {
            val d = village.doors.single { it.name == door }
            val at = village.tileAt(village.spawns.getValue(spawn))
            val doorTile = village.tileAt(PixelPoint(d.rect.x + d.rect.w / 2, d.rect.y + d.rect.h / 2))
            assertTrue(grid.isWalkable(at), "$spawn at $at")
            val steps = kotlin.math.abs(at.x - doorTile.x) + kotlin.math.abs(at.y - doorTile.y)
            assertTrue(steps <= 2, "$spawn near $door")
        }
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
        // A tile whose centre a collision rectangle covers is blocked; one no rectangle, water or edge touches is open.
        for (rect in village.collision) {
            val centre = village.tileAt(PixelPoint(rect.x + rect.w / 2, rect.y + rect.h / 2))
            val c = PixelPoint(centre.x * 16 + 8, centre.y * 16 + 8)
            if (c in rect) assertFalse(grid.isWalkable(centre), "collider at $centre")
        }
        // The player's start is open ground.
        assertTrue(grid.isWalkable(village.tileAt(village.spawns.getValue("player-start"))))
        // Off the map.
        assertFalse(grid.isWalkable(Tile(-1, 0)))
        assertFalse(grid.isWalkable(Tile(64, 0)))
    }

    @Test
    fun finds_doors_and_interactables_by_position() {
        val grid = CollisionGrid.of(village)
        for (door in village.doors) {
            val centre = PixelPoint(door.rect.x + door.rect.w / 2, door.rect.y + door.rect.h / 2)
            assertEquals(door.name, grid.doorAt(centre)?.name)
            assertEquals(door.name, grid.doorAt(village.tileAt(centre))?.name)
        }
        assertNull(grid.doorAt(village.spawns.getValue("player-start")))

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
        // The village has a river and a pond.
        assertTrue(water > 0)
    }

    @Test
    fun ctl870_no_one_walks_into_the_water_off_a_walkway() {
        val grid = CollisionGrid.of(village)
        // Every open tile next to the water stays a bank: stepping on into the water is refused, unless a bridge or a
        // pier holds that water tile.
        var banks = 0
        for (y in 0 until village.height) {
            for (x in 0 until village.width) {
                val tile = Tile(x, y)
                if (!isWater(tile) || onWalkway(tile)) continue
                assertFalse(grid.isWalkable(tile), "water at $tile")
                for ((dx, dy) in listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)) {
                    if (grid.isWalkable(Tile(x + dx, y + dy))) banks++
                }
            }
        }
        assertTrue(banks > 0, "the water has banks to fish from")
    }

    @Test
    fun ctl870_every_bridge_has_a_walkable_path_across_and_the_dock_from_the_bank() {
        val grid = CollisionGrid.of(village)
        assertEquals(
            // the studio keeps the objects in her order (CTL-914): the set, not the order, is the need
            setOf("Bridge" to "bridge", "Fishing dock" to "pier"),
            village.walkways.map { it.name to it.kind }.toSet(),
        )
        assertEquals(2, village.walkways.size)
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
                // A pier: from the bank at one end of its long side to its far end over the water.
                val vertical = way.rect.h >= way.rect.w
                val ends = if (vertical) {
                    listOf(
                        Tile(midCol, first.y - 1) to Tile(midCol, last.y),
                        Tile(midCol, last.y + 1) to Tile(midCol, first.y),
                    )
                } else {
                    listOf(
                        Tile(first.x - 1, midRow) to Tile(last.x, midRow),
                        Tile(last.x + 1, midRow) to Tile(first.x, midRow),
                    )
                }
                ends.first { (bank, _) -> grid.isWalkable(bank) && !isWater(bank) }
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
        // A `ground` sprite, or a tall tile a walkway holds (CTL-914: the studio stamps the dock on `tall`), lies flat.
        for (way in village.walkways) {
            val first = village.tileAt(PixelPoint(way.rect.x, way.rect.y))
            val last = village.tileAt(PixelPoint(way.rect.right - 1, way.rect.bottom - 1))
            for (y in first.y..last.y) {
                for (x in first.x..last.x) {
                    village.layers.filter { it.tall && it.gid(x, y) != 0 }.forEach { layer ->
                        assertTrue(village.liesFlat(layer, x, y), "${way.name}: tall tile at ($x, $y)")
                    }
                }
            }
        }
        val tall = village.layers.single { it.tall }
        val cells = (0 until village.height).flatMap { y -> (0 until village.width).map { x -> x to y } }
        val standing = cells.first { (x, y) ->
            tall.gid(x, y) != 0 && village.walkways.none { PixelPoint(x * 16 + 8, y * 16 + 8) in it.rect }
        }
        assertFalse(village.liesFlat(tall, standing.first, standing.second))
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
